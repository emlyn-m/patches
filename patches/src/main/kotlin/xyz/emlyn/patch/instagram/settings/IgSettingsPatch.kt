package xyz.emlyn.patch.instagram.settings

import app.morphe.patcher.Fingerprint
import xyz.emlyn.patch.shared.Constants.INSTAGRAM_COMPAT
import xyz.emlyn.patch.shared.Constants.SETTINGS_CLASS

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.resourcePatch
import app.morphe.util.findInstructionIndicesReversedOrThrow
import app.morphe.util.getFreeRegisterProvider
import app.morphe.util.indexOfFirstInstructionOrThrow
import app.morphe.util.indexOfFirstInstructionReversedOrThrow
import app.morphe.util.getReference
import app.morphe.util.writeRegister
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference
import xyz.emlyn.patch.instagram.IgPresence
import xyz.emlyn.patch.instagram.qbf.qbfResourcesPatch

private const val SETTINGS_ACTIVITY = "xyz.emlyn.patchextension.settings.SettingsActivity"
private const val SETTINGS_TITLE = "Patch settings"
private const val SETTINGS_TAG = "xyz_emlyn_morphe_settings"
private const val ICON_RES = "Lxyz/emlyn/patchextension/qbf/ig/IgQbfButton;->iconRes()I"

private val igSettingsResourcePatch = resourcePatch {
    execute {
        document("AndroidManifest.xml").use { doc ->
            val activity = doc.createElement("activity").apply {
                setAttribute("android:name", SETTINGS_ACTIVITY)
                setAttribute("android:exported", "false")
                setAttribute("android:theme", "@android:style/Theme.DeviceDefault")
            }
            doc.getElementsByTagName("application").item(0).appendChild(activity)
        }

    }
}

val igSettingsPatch = bytecodePatch {
    compatibleWith(INSTAGRAM_COMPAT)
    dependsOn(igSettingsResourcePatch)
    dependsOn(qbfResourcesPatch) // ic_lens_instagram, for the entry icon

    extendWith("extensions/extension.mpe")

    execute {
        IgPresence.settings = true
        val sentinel = StringLookupFingerprint.method.let { m ->
            m.findInstructionIndicesReversedOrThrow(Opcode.CONST_HIGH16)
                .map { m.getInstruction<NarrowLiteralInstruction>(it).narrowLiteral }
                .first { it > 0x7f00_0000 } or 0xffff
        }
        StringLookupFingerprint.method.apply {
            addInstructionsWithLabels(
                0,
                """
                const v0, $sentinel
                if-ne p1, v0, :not_ours
                const-string v0, "$SETTINGS_TITLE"
                return-object v0
                :not_ours
                nop
                """
            )
        }

        WhitehatSettingsFingerprint.apply {
            val (_, titleId, routeId, entryInit) = instructionMatches

            val literalValue = LiteralValueFingerprint.method.returnType
            val entryInitIsn = entryInit.getInstruction<RegisterRangeInstruction>()
            val routeIdIsn = routeId.getInstruction<OneRegisterInstruction>()

            val gateRegProvider = method.getFreeRegisterProvider(entryInit.index, 2)
            val gt1 = gateRegProvider.getFreeRegister4Bit()
            val gt2 = gateRegProvider.getFreeRegister4Bit()

            method.addInstructions(
                entryInit.index,
                """
                new-instance v$gt1, $literalValue
                sget-object v$gt2, Ljava/lang/Boolean;->TRUE:Ljava/lang/Boolean;
                invoke-direct {v$gt1, v$gt2}, $literalValue-><init>(Ljava/lang/Object;)V
                move-object/16 v${entryInitIsn.startRegister + 2}, v$gt1
                """
            )
            method.replaceInstruction(
                routeId.index,
                """
                const-string v${routeIdIsn.registerA}, "$SETTINGS_TAG"
                """
            )

            val titleIdReg = titleId.getInstruction<NarrowLiteralInstruction>().writeRegister!!
            method.replaceInstruction(
                titleId.index,
                """
                const v$titleIdReg, $sentinel
                """
            )

            val iconReg = entryInitIsn.startRegister + 5
            val iconSet = method.indexOfFirstInstructionReversedOrThrow(entryInit.index) {
                opcode == Opcode.MOVE_RESULT_OBJECT && writeRegister == iconReg
            }
            val wrap = method.getInstruction<ReferenceInstruction>(iconSet - 1).reference as MethodReference
            if (wrap.parameterTypes != listOf("Ljava/lang/Object;"))
                throw PatchException("unexpected settings icon wrapper: $wrap")
            val wrapRef = "${wrap.definingClass}->${wrap.name}(Ljava/lang/Object;)${wrap.returnType}"
            method.addInstructions(
                entryInit.index,
                """
                invoke-static {}, $ICON_RES
                move-result v$gt1
                invoke-static {v$gt1}, Ljava/lang/Integer;->valueOf(I)Ljava/lang/Integer;
                move-result-object v$gt1
                invoke-static {v$gt1}, $wrapRef
                move-result-object v$gt1
                move-object/16 v$iconReg, v$gt1
                """
            )
        }


        GotoRouteFingerprint.method.apply {
            val resolvedRouteClass = NativeRouteResolveFingerprint.method.instructions
                .filter { it.opcode == Opcode.NEW_INSTANCE }
                .map { it.getReference<TypeReference>()!!.type }
                .first { it != "Landroid/os/Bundle;" }
            val routeAnchor = indexOfFirstInstructionOrThrow {
                opcode == Opcode.CHECK_CAST && getReference<TypeReference>()?.type == resolvedRouteClass
            }

            val contextIndex = indexOfFirstInstructionReversedOrThrow(routeAnchor) {
                getReference<MethodReference>()?.name == "requireContext"
            }
            val contextReg = getInstruction<OneRegisterInstruction>(contextIndex + 1).registerA
            val routeIdIdx = indexOfFirstInstructionOrThrow(routeAnchor) {
                opcode == Opcode.IGET_OBJECT && getReference<FieldReference>()?.type == "Ljava/lang/String;"
            }
            val routeIdReg = getInstruction(routeIdIdx).writeRegister!!
            val tmpRegs = getFreeRegisterProvider(routeIdIdx + 1, 2, routeIdReg, contextReg)
            val tmpReg0 = tmpRegs.getFreeRegister4Bit()
            val tmpReg1 = tmpRegs.getFreeRegister4Bit()
            addInstructionsWithLabels(
                routeIdIdx + 1,
                """
                const-string v$tmpReg0, "$SETTINGS_TAG"
                invoke-virtual {v$tmpReg0, v$routeIdReg}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
                move-result v$tmpReg0
                if-eqz v$tmpReg0, :notours
                new-instance v$tmpReg0, Landroid/content/Intent;
                const-class v$tmpReg1, $SETTINGS_CLASS
                invoke-direct {v$tmpReg0, v$contextReg, v$tmpReg1}, Landroid/content/Intent;-><init>(Landroid/content/Context;Ljava/lang/Class;)V
                invoke-virtual {v$contextReg, v$tmpReg0}, Landroid/content/Context;->startActivity(Landroid/content/Intent;)V
                return-void
                :notours
                nop
                """
            )
        }


    }
}
