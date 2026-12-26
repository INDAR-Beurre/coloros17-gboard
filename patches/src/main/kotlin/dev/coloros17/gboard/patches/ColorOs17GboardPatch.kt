package dev.coloros17.gboard.patches

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.classDefByStrings
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableClass
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import dev.jason.gboardpatches.patches.gboard.shared.addInstructionsBeforeReturnOnAllPaths
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction35c
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter

private const val INPUT_VIEW_CLASS =
    "Lcom/google/android/libraries/inputmethod/inputview/InputView;"
private const val SOFT_KEY_VIEW_CLASS =
    "Lcom/google/android/libraries/inputmethod/widgets/SoftKeyView;"
private const val BASIC_POPUP_VIEW_CLASS =
    "Lcom/google/android/libraries/inputmethod/popup/BasicPopupView;"
private const val SILK_RECT_POPUP_VIEW_CLASS =
    "Lcom/google/android/libraries/inputmethod/popup/SilkRectangularPopupView;"
private const val MATERIAL_RECT_POPUP_VIEW_CLASS =
    "Lcom/google/android/libraries/inputmethod/popup/MaterialRectangularPopupView;"
private const val ACCESS_POINTS_PANEL_CLASS =
    "Lcom/google/android/libraries/inputmethod/accesspoint/widget/AccessPointsPanelV2;"

private const val KEYBOARD_RUNTIME =
    "Ldev/coloros17/gboard/extension/runtime/ColorOs17KeyboardRuntime;"
private const val MOTION_RUNTIME =
    "Ldev/coloros17/gboard/extension/motion/ColorOs17MotionRuntime;"
private const val POPUP_RUNTIME =
    "Ldev/coloros17/gboard/extension/motion/ColorOs17PopupRuntime;"

internal val colorOs17UiPatch = patch(
    description = "Transforms Gboard with ColorOS 17 frosted glass backdrop blur, luminous top/bottom contour glow, dynamic wallpaper Monet Enter accent, 120fps spring key press & neighbor glow animations, minimal monochrome key popups, ColorOS icons & typography, full sub-panel glass theming, optional O-Haptics, and a live customization screen.",
) {
    compatibleWith(Constants.COMPATIBILITY_GBOARD)

    dependsOn(colorOs17SettingsResourcePatch)

    extendWith("extensions/coloros17-gboard.mpe")

    execute {
        val bar = classDefByStrings("in_color_start").flatMap { owner ->
            mutableClassDefBy(owner.type).methods.filter { method ->
                method.parameterTypes.map { it.toString() } == listOf("Landroid/view/View;", "F") &&
                    method.accessFlags and AccessFlags.STATIC.value != 0 &&
                    method.implementation?.instructions?.any {
                        ((it as? ReferenceInstruction)?.reference as? StringReference)?.string == ".keytop.for-action-key"
                    } == true
            }
        }.single()
        val code = bar.implementation!!.instructions
        val colors = code.indices.filter { i ->
            val ref = (code[i] as? ReferenceInstruction)?.reference as? MethodReference
            code[i].opcode == Opcode.INVOKE_STATIC && ref?.returnType == "[I" &&
                ref.parameterTypes.map { it.toString() } == listOf("I", "Landroid/content/Context;", "I")
        }
        check(colors.size == 2 && colors[1] == colors[0] + 3)
        val (light, dark) = colors.map {
            check(code[it + 1].opcode == Opcode.MOVE_RESULT_OBJECT)
            (code[it + 1] as OneRegisterInstruction).registerA
        }
        // No register is free here. Borrow the palette mode constant and restore it, as later code reads it again.
        val temp = (code[colors.first()] as Instruction35c).registerE
        val constant = code[colors.first() - 1]
        check(constant.opcode == Opcode.CONST_4 && (constant as OneRegisterInstruction).registerA == temp)
        val mode = (constant as NarrowLiteralInstruction).narrowLiteral
        check(temp != light && temp != dark && maxOf(light, dark) <= 15)

        // The diamond shader has its own white-to-accent blend. Override only its output,
        // before the color is widened to a long. Insert the later hook first to keep indices stable.
        val blend = code.indices.single { i ->
            val ref = (code[i] as? ReferenceInstruction)?.reference as? MethodReference
            code[i].opcode == Opcode.INVOKE_STATIC && ref?.returnType == "I" &&
                ref.parameterTypes.map { it.toString() } == listOf("I", "I", "F") &&
                code[i + 1].opcode == Opcode.MOVE_RESULT && code[i + 2].opcode == Opcode.INT_TO_LONG
        }
        val white = code[blend - 1]
        check(white.opcode == Opcode.CONST_4 && (white as NarrowLiteralInstruction).narrowLiteral == -1 &&
            (white as OneRegisterInstruction).registerA == (code[blend] as Instruction35c).registerC)
        val color = (code[blend + 1] as OneRegisterInstruction).registerA
        // The first blend input is no longer needed after the call, so it can hold the View.
        val scratch = (code[blend] as Instruction35c).registerC
        check(blend > colors.last() && scratch != color && maxOf(scratch, color) <= 15)
        bar.addInstructions(blend + 2, """
            move-object/from16 v$scratch, p0
            invoke-static {v$scratch, v$color}, $KEYBOARD_RUNTIME->ramblerSparkleColor(Landroid/view/View;I)I
            move-result v$color
        """.trimIndent())

        bar.addInstructions(colors.last() + 2, """
            move-object/from16 v$temp, p0
            invoke-static {v$temp, v$light, v$dark}, $KEYBOARD_RUNTIME->tintRambler(Landroid/view/View;[I[I)V
            const/4 v$temp, $mode
        """.trimIndent())

        val insetsType = "Landroid/inputmethodservice/InputMethodService\$Insets;"
        val compute = mutableClassDefBy("Lpki;").methods.single {
            it.name == "onComputeInsets" && it.parameterTypes.map { p -> p.toString() } == listOf(insetsType)
        }
        val exits = compute.implementation!!.instructions
            .mapIndexedNotNull { i, op -> i.takeIf { op.opcode == Opcode.RETURN_VOID } }
        check(exits.isNotEmpty())
        exits.asReversed().forEach { index ->
            compute.addInstructionsBeforeReturnOnAllPaths(index,
                "invoke-static/range {p0 .. p1}, $KEYBOARD_RUNTIME->adjustDockedInsets(Landroid/inputmethodservice/InputMethodService;$insetsType)V")
        }

        val request = mutableClassDefBy("Lgge;").methods.single {
            it.name == "e" && it.returnType == "Landroid/view/inputmethod/InlineSuggestionsRequest;"
        }
        val instructions = request.implementation!!.instructions
        val styleIndex = instructions.indices.single { index ->
            val ref = (instructions[index] as? ReferenceInstruction)?.reference as? MethodReference
            ref?.parameterTypes?.map { it.toString() } == listOf(
                "Landroid/widget/inline/InlinePresentationSpec\$Builder;", "Landroid/os/Bundle;")
        }
        val bundle = (instructions[styleIndex] as Instruction35c).registerD
        // The version key in v3 is dead after putStringArrayList. p1 is outside invoke-static's range.
        check(bundle != 3 && (instructions[styleIndex - 1] as Instruction35c).registerD == 3)
        request.addInstructions(styleIndex, """
            move-object/from16 v3, p1
            invoke-static {v3, v$bundle}, $KEYBOARD_RUNTIME->styleInlineSuggestions(Landroid/content/Context;Landroid/os/Bundle;)V
        """.trimIndent())

        // 1. InputView lifecycle hooks (live backdrop blur, contour glow, keycaps, Monet Enter, seamless nav)
        val inputView = mutableClassDefBy(INPUT_VIEW_CLASS)
        hookOrAddOverride(
            targetClass = inputView,
            methodName = "onAttachedToWindow",
            parameterTypes = emptyList(),
            accessFlags = AccessFlags.PROTECTED.value,
            registerCount = 1,
            superCall = { superType -> "invoke-super {p0}, $superType->onAttachedToWindow()V" },
            hookInvocation = "invoke-static {p0}, $KEYBOARD_RUNTIME->onInputViewAttached(Landroid/view/View;)V",
            hookBeforeSuper = false,
        )
        hookOrAddOverride(
            targetClass = inputView,
            methodName = "onDetachedFromWindow",
            parameterTypes = emptyList(),
            accessFlags = AccessFlags.PROTECTED.value,
            registerCount = 1,
            superCall = { superType -> "invoke-super {p0}, $superType->onDetachedFromWindow()V" },
            hookInvocation = "invoke-static {p0}, $KEYBOARD_RUNTIME->onInputViewDetached(Landroid/view/View;)V",
            hookBeforeSuper = true,
        )
        hookOrAddOverride(
            targetClass = inputView,
            methodName = "onWindowVisibilityChanged",
            parameterTypes = listOf("I"),
            accessFlags = AccessFlags.PROTECTED.value,
            registerCount = 2,
            superCall = { superType -> "invoke-super {p0, p1}, $superType->onWindowVisibilityChanged(I)V" },
            hookInvocation = "invoke-static {p0, p1}, $KEYBOARD_RUNTIME->onInputViewWindowVisibilityChanged(Landroid/view/View;I)V",
            hookBeforeSuper = false,
        )
        hookOrAddBooleanOverride(
            targetClass = inputView,
            methodName = "dispatchTouchEvent",
            parameterTypes = listOf("Landroid/view/MotionEvent;"),
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 3,
            superCall = { superType -> "invoke-super {p0, p1}, $superType->dispatchTouchEvent(Landroid/view/MotionEvent;)Z" },
            hookInvocation = "invoke-static {p0, p1}, $MOTION_RUNTIME->onInputViewTouchEvent(Landroid/view/View;Landroid/view/MotionEvent;)V",
        )

        // 2. SoftKeyView touch & press hooks (120fps spring squeeze, AGSL fingertip spotlight, O-Haptics 490)
        val softKeyView = mutableClassDefBy(SOFT_KEY_VIEW_CLASS)
        hookOrAddOverride(
            targetClass = softKeyView,
            methodName = "setPressed",
            parameterTypes = listOf("Z"),
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 2,
            superCall = { superType -> "invoke-super {p0, p1}, $superType->setPressed(Z)V" },
            hookInvocation = "invoke-static {p0, p1}, $MOTION_RUNTIME->onKeyPressedChanged(Landroid/view/View;Z)V",
            hookBeforeSuper = false,
        )
        hookOrAddOverride(
            targetClass = softKeyView,
            methodName = "drawableHotspotChanged",
            parameterTypes = listOf("F", "F"),
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 3,
            superCall = { superType -> "invoke-super {p0, p1, p2}, $superType->drawableHotspotChanged(FF)V" },
            hookInvocation = "invoke-static {p0, p1, p2}, $MOTION_RUNTIME->onKeyHotspotChanged(Landroid/view/View;FF)V",
            hookBeforeSuper = false,
        )

        // 3. PopupView hooks (minimal monochrome key preview popups and frosted multi-choice strips)
        for (popupClassName in listOf(BASIC_POPUP_VIEW_CLASS, SILK_RECT_POPUP_VIEW_CLASS, MATERIAL_RECT_POPUP_VIEW_CLASS)) {
            val popupView = mutableClassDefBy(popupClassName)
            hookOrAddOverride(
                targetClass = popupView,
                methodName = "onAttachedToWindow",
                parameterTypes = emptyList(),
                accessFlags = AccessFlags.PROTECTED.value,
                registerCount = 1,
                superCall = { superType -> "invoke-super {p0}, $superType->onAttachedToWindow()V" },
                hookInvocation = "invoke-static {p0}, $POPUP_RUNTIME->onPopupAttached(Landroid/view/View;)V",
                hookBeforeSuper = false,
            )
            hookOrAddOverride(
                targetClass = popupView,
                methodName = "onVisibilityChanged",
                parameterTypes = listOf("Landroid/view/View;", "I"),
                accessFlags = AccessFlags.PROTECTED.value,
                registerCount = 3,
                superCall = { superType -> "invoke-super {p0, p1, p2}, $superType->onVisibilityChanged(Landroid/view/View;I)V" },
                hookInvocation = "invoke-static {p0, p2}, $POPUP_RUNTIME->onPopupVisibilityChanged(Landroid/view/View;I)V",
                hookBeforeSuper = false,
            )
        }

        // The long-press menu's show (extra boolean) and hide animators
        val menuAnimators = mutableClassDefBy(SILK_RECT_POPUP_VIEW_CLASS).methods.filter {
            it.returnType == "Landroid/animation/Animator;" && it.implementation != null
        }
        check(menuAnimators.size == 2)
        menuAnimators.forEach { method ->
            val opening = if (method.parameterTypes.size == 2) 1 else 0
            val registers = method.implementation!!.registerCount
            val self = registers - method.parameterTypes.size - 1
            // Both methods return a local and are done with every other one.
            method.implementation!!.instructions
                .mapIndexedNotNull { i, op -> i.takeIf { op.opcode == Opcode.RETURN_OBJECT } }
                .asReversed().forEach { index ->
                    val result = (method.implementation!!.instructions[index] as OneRegisterInstruction).registerA
                    val flag = (0 until self).first { it != result }
                    check(result < self)
                    method.addInstructionsBeforeReturnOnAllPaths(index, """
                        const/4 v$flag, $opening
                        invoke-static {v$result, p0, v$flag}, $POPUP_RUNTIME->tuneMenu(Landroid/animation/Animator;Landroid/view/View;Z)Landroid/animation/Animator;
                        move-result-object v$result
                    """.trimIndent())
                }
        }

        // 4. AccessPointsPanelV2 hooks (Toolbox overflow menu: Settings, Sticker, GIF, Theme, One-handed, Text editing)
        val panelClass = mutableClassDefBy(ACCESS_POINTS_PANEL_CLASS)
        hookOrAddOverride(
            targetClass = panelClass,
            methodName = "onAttachedToWindow",
            parameterTypes = emptyList(),
            accessFlags = AccessFlags.PROTECTED.value,
            registerCount = 1,
            superCall = { superType -> "invoke-super {p0}, $superType->onAttachedToWindow()V" },
            hookInvocation = "invoke-static {p0}, $KEYBOARD_RUNTIME->onAccessPointsPanelAttached(Landroid/view/View;)V",
            hookBeforeSuper = false,
        )
        hookOrAddOverride(
            targetClass = panelClass,
            methodName = "onVisibilityChanged",
            parameterTypes = listOf("Landroid/view/View;", "I"),
            accessFlags = AccessFlags.PROTECTED.value,
            registerCount = 3,
            superCall = { superType -> "invoke-super {p0, p1, p2}, $superType->onVisibilityChanged(Landroid/view/View;I)V" },
            hookInvocation = "invoke-static {p0, p2}, $KEYBOARD_RUNTIME->onAccessPointsPanelVisibilityChanged(Landroid/view/View;I)V",
            hookBeforeSuper = false,
        )
    }
}

private fun hookOrAddOverride(
    targetClass: MutableClass,
    methodName: String,
    parameterTypes: List<String>,
    accessFlags: Int,
    registerCount: Int,
    superCall: (String) -> String,
    hookInvocation: String,
    hookBeforeSuper: Boolean,
) {
    val existing = targetClass.methods.firstOrNull {
        it.name == methodName && it.returnType == "V" && it.parameterTypes.map { p -> p.toString() } == parameterTypes
    }
    if (existing != null) {
        existing.addInstructions(0, hookInvocation)
        return
    }

    val superType = targetClass.superclass
        ?: error("Class ${targetClass.type} has no superclass")
    val body = if (hookBeforeSuper) {
        """
            $hookInvocation
            ${superCall(superType)}
            return-void
        """.trimIndent()
    } else {
        """
            ${superCall(superType)}
            $hookInvocation
            return-void
        """.trimIndent()
    }

    val method = ImmutableMethod(
        targetClass.type,
        methodName,
        parameterTypes.map { ImmutableMethodParameter(it, emptySet(), null) },
        "V",
        accessFlags,
        emptySet(),
        emptySet(),
        ImmutableMethodImplementation(
            registerCount,
            emptyList(),
            emptyList(),
            emptyList(),
        ),
    ).toMutable()

    method.addInstructions(0, body)
    targetClass.methods.add(method)
}

private fun hookOrAddBooleanOverride(
    targetClass: MutableClass,
    methodName: String,
    parameterTypes: List<String>,
    accessFlags: Int,
    registerCount: Int,
    superCall: (String) -> String,
    hookInvocation: String,
) {
    val existing = targetClass.methods.firstOrNull {
        it.name == methodName && it.returnType == "Z" && it.parameterTypes.map { p -> p.toString() } == parameterTypes
    }
    if (existing != null) {
        existing.addInstructions(0, hookInvocation)
        return
    }

    val superType = targetClass.superclass
        ?: error("Class ${targetClass.type} has no superclass")
    val body = """
        $hookInvocation
        ${superCall(superType)}
        move-result v0
        return v0
    """.trimIndent()

    val method = ImmutableMethod(
        targetClass.type,
        methodName,
        parameterTypes.map { ImmutableMethodParameter(it, emptySet(), null) },
        "Z",
        accessFlags,
        emptySet(),
        emptySet(),
        ImmutableMethodImplementation(
            registerCount,
            emptyList(),
            emptyList(),
            emptyList(),
        ),
    ).toMutable()

    method.addInstructions(0, body)
    targetClass.methods.add(method)
}
