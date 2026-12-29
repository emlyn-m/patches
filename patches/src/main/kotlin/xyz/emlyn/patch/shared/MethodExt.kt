package xyz.emlyn.patch.shared

import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference


fun Method.references() = (implementation?.instructions ?: emptyList())
    .mapNotNull { (it as? ReferenceInstruction)?.reference }

val MutableMethod.isStatic get() = AccessFlags.STATIC.isSet(accessFlags)
val MutableMethod.params get() = parameterTypes.map { it.toString() }
fun slots(type: String) = if (type == "J" || type == "D") 2 else 1

// p-register for parameter index
fun MutableMethod.paramReg(index: Int) =
    "p${(if (isStatic) 0 else 1) + params.take(index).sumOf(::slots)}"

// Smali descriptors for splicing into instruction strings, e.g. "invoke-virtual {v0}, ${ref.smali()}"
fun MethodReference.smali() = "$definingClass->$name(${parameterTypes.joinToString("")})$returnType"
fun FieldReference.smali() = "$definingClass->$name:$type"
