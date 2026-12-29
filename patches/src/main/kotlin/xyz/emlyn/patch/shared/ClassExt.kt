package xyz.emlyn.patch.shared

import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import com.android.tools.smali.dexlib2.iface.reference.FieldReference

// Kotlin data class properties in declaration (= primary ctor = toString label) order, as read by hashCode().
// Don't pair a toString() label with the next field read: R8 hoists consts/reads past each other and into
// outlined helpers, e.g. DisplayTextRange reads startIdx before its label, so "next read" would give endIdx.
fun BytecodePatchContext.dataClassFields(definingClass: String): List<FieldReference> =
    classDefBy(definingClass).methods
        .singleOrNull { it.name == "hashCode" && it.parameterTypes.isEmpty() }
        ?.references()?.filterIsInstance<FieldReference>()
        ?.filter { it.definingClass == definingClass }?.distinct()
        ?.takeIf { it.isNotEmpty() }
        ?: throw PatchException("failed to read data class fields of $definingClass")

// Property at a declaration index, checked against its expected type so a layout change fails loudly.
fun List<FieldReference>.property(index: Int, type: String, what: String) =
    getOrNull(index)?.takeIf { it.type == type }
        ?: throw PatchException("unexpected data class shape for $what: ${getOrNull(index)}")

fun List<FieldReference>.singleOfType(type: String, what: String) =
    singleOrNull { it.type == type } ?: throw PatchException("expected exactly one $type field for $what")
