package xyz.emlyn.patch.twitter.noads

import xyz.emlyn.patch.shared.Constants.TWITTER_COMPAT

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.methodCall
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.util.getReference
import app.morphe.util.findInstructionIndicesReversedOrThrow
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.util.MethodUtil
import xyz.emlyn.patch.twitter.TwtEnabled

private fun Instruction.argRegisters(): List<Int> = when (this) {
    is RegisterRangeInstruction -> (startRegister until startRegister + registerCount).toList()
    is FiveRegisterInstruction -> listOf(registerC, registerD, registerE, registerF, registerG).take(registerCount)
    else -> throw IllegalStateException("not an invoke: $opcode")
}

@Suppress("unused")
val noAdsPatch = bytecodePatch(
    name = "Hide Ads",
    description = "Removes promoted posts and image ads from timelines.",
    default = true
) {
    compatibleWith(TWITTER_COMPAT)

    execute {
        TwtEnabled.noAds = true
        val postType = UrtTimelinePostFingerprint.originalClassDef.type
        val adType = UrtTimelineRtbImageAdFingerprint.originalClassDef.type
        val promotedType = TimelinePromotedMetadataFingerprint.originalClassDef.type

        // timelines read from local db via this, all callers drop nulls.
        val toTimelineItem = Fingerprint(
            accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC, AccessFlags.FINAL),
            parameters = listOf("L", "Ljava/util/LinkedHashMap;", "Ljava/util/LinkedHashMap;", "L"),
            filters = listOf(
                methodCall(definingClass = adType, name = "<init>"),
                methodCall(definingClass = postType, name = "<init>"),
            )
        )

        toTimelineItem.method.apply {
            // UrtTimelinePost(..., promotedMetadata, ...): drop if promotedMetadata != null
            findInstructionIndicesReversedOrThrow(
                methodCall(definingClass = postType, name = "<init>")
            ).forEach { i ->
                val ctor = getInstruction(i)
                val params = ctor.getReference<MethodReference>()!!.parameterTypes
                val promotedIdx = params.indexOfFirst { it.toString() == promotedType }
                if (promotedIdx < 0) return@forEach

                // registers used by `this` + preceding params (wide types count double)
                val regOffset = MethodUtil.getParameterRegisterCount(params.take(promotedIdx), false)
                val promotedReg = ctor.argRegisters()[regOffset]

                addInstructionsWithLabels(
                    i + 1,
                    """
                    if-eqz v$promotedReg, :organic
                    const/4 v$promotedReg, 0x0
                    return-object v$promotedReg
                    :organic
                    nop
                    """
                )
            }

            // UrtTimelineRtbImageAd
            findInstructionIndicesReversedOrThrow(
                methodCall(definingClass = adType, name = "<init>")
            ).forEach { i ->
                val ret = getInstruction(i + 1)
                check(ret.opcode == Opcode.RETURN_OBJECT) { "expected return after RtbImageAd ctor" }
                addInstructions(
                    i + 1,
                    "const/4 v${(ret as OneRegisterInstruction).registerA}, 0x0"
                )
            }
        }
    }
}
