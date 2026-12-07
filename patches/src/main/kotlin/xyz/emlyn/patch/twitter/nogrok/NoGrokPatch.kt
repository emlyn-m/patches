package xyz.emlyn.patch.twitter.nogrok

import app.morphe.patcher.Fingerprint
import xyz.emlyn.patch.shared.Constants.TWITTER_COMPAT
import xyz.emlyn.patch.shared.Constants.LOG_CLASS

import app.morphe.patcher.patch.bytecodePatch
import app.morphe.util.getReference
import app.morphe.util.findInstructionIndicesReversedOrThrow
import app.morphe.patcher.opcode
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.util.getFreeRegisterProvider
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction20t
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21t
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22c
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import app.morphe.util.findInstructionIndicesReversedOrThrow
import xyz.emlyn.patch.twitter.TwtEnabled

@Suppress("unused")
val noGrokPatch = bytecodePatch(
    name = "Disable Grok",
    description = "Removes various Grok triggers.",
    default = true
) {
    compatibleWith(TWITTER_COMPAT)
    extendWith("extensions/extension.mpe")

    execute {
        TwtEnabled.noGrok = true
        TitlebarButtonFingerprint.apply {
            val branch = instructionMatches.last()

            val jmpTarget = method.getInstruction<BuilderInstruction21t>(branch.index).target
            method.replaceInstruction(
                branch.index,
                BuilderInstruction20t(Opcode.GOTO_16, jmpTarget)
            )
        }

        // primary ctor is the one without the trailing default-args mask
        ProfileMenuItemsFingerprint.classDef.methods.first {
            it.name == "<init>" && it.parameterTypes.last() != "I"
        }.addInstructions(
            0,
            """
            const/4 p1, 0x0
            """
        )

        // setting the actions bit (0x10) in the default mask makes TopAppBar
        // substitute its default, actions = null
        SheetTopBarFingerprint.apply {
            val mask = instructionMatches.first()
            val reg = method.getInstruction<OneRegisterInstruction>(mask.index).registerA
            method.replaceInstruction(
                mask.index,
                "const/16 v$reg, ${0x7de8 or 0x10}"
            )
        }
    }

    finalize {
        if (!TwtEnabled.qbf) {
            val (loadShouldShow, _, _) = ShouldShowGrokButtonFingerprint.instructionMatches
            val shouldShowRef =
                (ShouldShowGrokButtonFingerprint.method.getInstruction(loadShouldShow.index) as BuilderInstruction22c).getReference<FieldReference>()!!

            Fingerprint(
                definingClass = shouldShowRef.definingClass,
                name = "<init>",
                filters = listOf(
                    opcode(Opcode.IPUT_BOOLEAN)
                )
            ).method.apply {
                val inst = instructions.first { inst ->
                    (inst.opcode == Opcode.IPUT_BOOLEAN) && (inst.getReference<FieldReference>()!!.name == shouldShowRef.name)
                } as BuilderInstruction22c
                addInstructions(
                    inst.location.index,
                    """
                    const/4 v${inst.registerA}, 0
                    """
                )
            }

        }
    }
}
