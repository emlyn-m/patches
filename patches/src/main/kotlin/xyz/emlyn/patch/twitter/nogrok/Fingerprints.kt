package xyz.emlyn.patch.twitter.nogrok

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.InstructionLocation
import app.morphe.patcher.InstructionLocation.MatchAfterImmediately
import app.morphe.patcher.literal
import app.morphe.patcher.methodCall
import app.morphe.patcher.opcode
import app.morphe.patcher.string
import app.morphe.patcher.resourceLiteral
import app.morphe.patcher.resource.ResourceType
import com.android.tools.smali.dexlib2.Opcode


// focused view top bar: Text(post_details_title) followed by
//   if (showGrokButton.value) IconButton(grok)
object TitlebarButtonFingerprint : Fingerprint(
    name = "invoke",
    filters = listOf(
        resourceLiteral(ResourceType.STRING, "post_details_title"),
        methodCall(smali = "Ljava/lang/Boolean;->booleanValue()Z"),
        opcode(Opcode.MOVE_RESULT, MatchAfterImmediately()),
        opcode(Opcode.IF_EQZ, MatchAfterImmediately())
    )
)

// profile header buttons, askGrokItem is nullable
object ProfileMenuItemsFingerprint : Fingerprint(
    name = "toString",
    filters = listOf(
        string("ProfileMenuItems(askGrokItem=")
    )
)

// top bar (post_detail, e.g. viewing post with link opened):
//   TopAppBar(nav = back, title = post_details_title, actions = { IconButton(grok) })
// fingerprint on default-args to TopAppBar: 0x7de8
object SheetTopBarFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf(
        "I",
        "Landroidx/compose/runtime/Composer;",
        "Landroidx/compose/ui/Modifier;",
        "Lkotlin/jvm/functions/Function0;",
        "Lkotlin/jvm/functions/Function0;"
    ),
    filters = listOf(
        literal(0x7de8)
    )
)

// todo: consider merging with twitter.qbf.ShouldShowGrokButtonFingerprint
object ShouldShowGrokButtonFingerprint : Fingerprint(
    filters = listOf(
        opcode(Opcode.IGET_BOOLEAN),
        opcode(Opcode.IF_EQZ, location = MatchAfterImmediately()),
        resourceLiteral(
            ResourceType.STRING,
            "post_option_ask_grok",
            location = InstructionLocation.MatchAfterWithin(5)
        ),
    ),
)
