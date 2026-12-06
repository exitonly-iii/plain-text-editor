package com.example.plaintexteditor.ui.editor

import android.content.Context
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.ActionMode
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.abs

/**
 * 只为了能在光标移动时通知外面；其它行为和普通 EditText 完全一样。
 *
 * 光标/选区一变就通知上层（用来算行号），并请外层 ScrollView 把光标滚进可视区域。
 */
private class CursorTrackingEditText(context: Context) : EditText(context) {

    /** 光标（选区起点）变化时回调，参数是字符偏移量 */
    var onCursorMoved: ((Int) -> Unit)? = null

    /** 光标变化后请求滚动，参数是字符偏移量 */
    var onCursorNeedsScroll: ((Int) -> Unit)? = null

    /** 当前打开的是哪个文件。换文件时上层用它决定要不要把光标归零 */
    var documentKey: String? = null

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        onCursorMoved?.invoke(selectionStart)
        onCursorNeedsScroll?.invoke(selectionEnd)
    }

    /** 主动请求把当前光标滚进可视区域 */
    fun notifyCursorNeedsScroll() {
        onCursorNeedsScroll?.invoke(selectionEnd)
    }
}

/**
 * 编辑区的滚动容器。
 *
 * EditText 自己会请求父容器“不要拦截触摸”（为了处理选区），
 * 这会让上下拖动很难滚动。这里在“没有选区”时忽略这个请求，
 * 让垂直拖动优先滚动；一旦已经选中文字，仍把控制权交回 EditText。
 */
private class EditorScrollView(context: Context) : ScrollView(context) {

    var editorView: EditText? = null

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var dragging = false

    override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
        val selecting = editorView?.hasSelection() == true
        super.requestDisallowInterceptTouchEvent(
            if (selecting) disallowIntercept else false,
        )
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                dragging = false
                // 新手势开始前清掉上一次的“不要拦截”，否则会一直滚不动
                super.requestDisallowInterceptTouchEvent(false)
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = abs(ev.x - downX)
                val dy = abs(ev.y - downY)
                if (!dragging && dy > touchSlop && dy > dx) {
                    dragging = true
                }
                if (dragging) return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> dragging = false
        }
        return super.onInterceptTouchEvent(ev)
    }
}

/** 让某个字符偏移所在的行滚进可视区域（滚动由外层 ScrollView 负责） */
private fun ensureOffsetVisible(scrollView: ScrollView, editText: EditText, offset: Int) {
    val layout = editText.layout ?: return
    val viewHeight = scrollView.height
    if (viewHeight <= 0) return

    val safeOffset = offset.coerceIn(0, editText.text.length)
    val line = layout.getLineForOffset(safeOffset)
    val lineTop = editText.paddingTop + layout.getLineTop(line)
    val lineBottom = editText.paddingTop + layout.getLineBottom(line)
    val margin = (editText.lineHeight * 1.5f).toInt()

    val visibleTop = scrollView.scrollY
    val visibleBottom = visibleTop + viewHeight
    val target = when {
        lineTop < visibleTop + margin -> lineTop - margin
        lineBottom > visibleBottom - margin -> lineBottom - viewHeight + margin
        else -> return
    }

    val contentHeight = scrollView.getChildAt(0)?.height ?: 0
    val maxScroll = (contentHeight - viewHeight).coerceAtLeast(0)
    scrollView.scrollTo(0, target.coerceIn(0, maxScroll))
}

/** 长按菜单里不想要的项：系统/输入法塞进来的「AI 帮写」「分享」 */
private val UNWANTED_MENU_TITLES = listOf("AI", "帮写", "分享")

private fun stripExtraSelectionItems(menu: Menu) {
    menu.removeItem(android.R.id.textAssist)
    menu.removeItem(android.R.id.shareText)

    val extraIds = ArrayList<Int>()
    for (index in 0 until menu.size()) {
        val item = menu.getItem(index)
        val title = item.title?.toString().orEmpty()
        if (UNWANTED_MENU_TITLES.any { title.contains(it, ignoreCase = true) }) {
            extraIds.add(item.itemId)
        }
    }
    extraIds.forEach { menu.removeItem(it) }
}

/**
 * 替换掉系统默认的长按菜单回调。
 *
 * 只做两件事：去掉「AI 帮写 / 分享」；把全选 / 剪切 / 复制 / 粘贴这些标准动作
 * 交回给 EditText 自己处理 —— 这样既清干净了菜单，又不会把复制粘贴弄坏。
 */
private class CleanActionModeCallback(
    private val editText: EditText,
) : ActionMode.Callback {

    override fun onCreateActionMode(mode: ActionMode?, menu: Menu?): Boolean {
        menu?.let { stripExtraSelectionItems(it) }
        return true
    }

    override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?): Boolean {
        menu?.let { stripExtraSelectionItems(it) }
        return true
    }

    override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?): Boolean {
        val itemId = item?.itemId ?: return false
        return when (itemId) {
            android.R.id.selectAll,
            android.R.id.cut,
            android.R.id.copy,
            android.R.id.paste,
            android.R.id.pasteAsPlainText,
            android.R.id.undo,
            android.R.id.redo,
            -> {
                editText.onTextContextMenuItem(itemId)
                true
            }

            else -> false
        }
    }

    override fun onDestroyActionMode(mode: ActionMode?) = Unit
}

/**
 * 一次“请把光标 / 选区放到这里”的请求。
 * token 每次变化才会被应用一次，所以不会和用户自己的光标打架。
 */
data class SelectionRequest(
    val token: Int,
    val start: Int,
    val end: Int,
)

/**
 * 编辑区（真正的文本输入控件）。
 *
 * 结构是：ScrollView → [EditText, 空白尾巴]
 * - 文字在 EditText 里，高度随内容增长，自身不滚动；
 * - 后面跟一个约 0.9 屏高的空白 View：内容满屏后还能继续往上拉，
 *   光标可以停在屏幕上半部分，而多出来的只是空白，不会产生新行；
 * - 外层 ScrollView 负责滚动，右侧也有原生滚动条；
 * - 光标移动、输入法方向键移动时，外层会立刻把光标所在行滚进可视区域。
 *
 * @param text 当前文本（由上层保存，控件只负责显示和回调）
 * @param onTextChange 用户每打一个字都会回调一次，把最新文本交回上层
 * @param monospace 是否用等宽字体。默认 false = 用系统默认字体
 * @param documentKey 当前文件的路径；换文件时用来决定是否把光标归零
 * @param selectionRequest 一次性请求：把光标 / 选区放到指定位置（查找跳转、替换后定位用）
 * @param onCursorOffsetChanged 光标移动时回调（传字符偏移量），用来算“当前在第几行”
 * @param fontSizeSp 字号（sp），来自设置页
 */
@Composable
fun PlainTextEditor(
    text: String,
    onTextChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    monospace: Boolean = false,
    documentKey: String? = null,
    selectionRequest: SelectionRequest? = null,
    onCursorOffsetChanged: (Int) -> Unit = {},
    fontSizeSp: Float = 16f,
) {
    val currentOnTextChange by rememberUpdatedState(newValue = onTextChange)
    val currentOnCursorMoved by rememberUpdatedState(newValue = onCursorOffsetChanged)
    val currentTextColor = MaterialTheme.colorScheme.onSurface.toArgb()

    AndroidView(
        modifier = modifier,
        factory = { context ->
            val density = context.resources.displayMetrics.density
            val horizontalPadding = (16 * density).toInt()
            val verticalPadding = (12 * density).toInt()

            val editText = CursorTrackingEditText(context).apply {
                onCursorMoved = { offset -> currentOnCursorMoved(offset) }

                // 去掉 EditText 自带的背景（那是一条下划线）
                setBackgroundColor(AndroidColor.TRANSPARENT)
                gravity = Gravity.TOP or Gravity.START

                // 多行纯文本，并且关掉输入法的自动纠错/建议
                inputType = InputType.TYPE_CLASS_TEXT or
                    InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                    InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                setSingleLine(false)

                // 文字自动换行；纵向滚动交给外层 ScrollView，控件自身不滚动
                setHorizontallyScrolling(false)
                isVerticalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER

                // 不要输入法进入横屏全屏编辑模式（那会盖住编辑器自己的顶栏）
                imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or
                    EditorInfo.IME_FLAG_NO_FULLSCREEN

                // 字体：默认系统字体；要等宽字体就传 monospace = true
                typeface = if (monospace) Typeface.MONOSPACE else Typeface.DEFAULT
                setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp)
                setLineSpacing(0f, 1.2f)
                setIncludeFontPadding(false)
                setPadding(horizontalPadding, verticalPadding, horizontalPadding, verticalPadding)
                setTextColor(currentTextColor)

                // 长按 / 光标的浮动菜单：去掉系统/输入法塞进来的「AI 帮写」与「分享」
                customSelectionActionModeCallback = CleanActionModeCallback(this)
                customInsertionActionModeCallback = CleanActionModeCallback(this)

                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(
                        s: CharSequence?,
                        start: Int,
                        count: Int,
                        after: Int,
                    ) = Unit

                    override fun onTextChanged(
                        s: CharSequence?,
                        start: Int,
                        before: Int,
                        count: Int,
                    ) = Unit

                    override fun afterTextChanged(s: Editable?) {
                        currentOnTextChange(s?.toString().orEmpty())
                        // 打完一行 / 换行后马上请求滚动，避免“先卡一下再滚”
                        post { notifyCursorNeedsScroll() }
                    }
                })
            }

            val footer = View(context)

            // ScrollView 只能有一个直接子视图，所以中间放一个竖直线性布局
            val content = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(
                    editText,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ),
                )
                addView(
                    footer,
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0),
                )
            }

            val scrollView = EditorScrollView(context).apply {
                isFillViewport = true
                isSmoothScrollingEnabled = true
                isVerticalScrollBarEnabled = true
                scrollBarStyle = View.SCROLLBARS_INSIDE_INSET
                overScrollMode = View.OVER_SCROLL_ALWAYS
                editorView = editText
                addView(
                    content,
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ),
                )

                // 空白尾巴的高度跟着可视区域走（约 0.9 屏）
                addOnLayoutChangeListener { view, _, top, _, bottom, _, _, _, _ ->
                    val height = bottom - top
                    if (height > 0) {
                        val target = (height * 0.9f).toInt()
                        val params = footer.layoutParams
                        if (params != null && params.height != target) {
                            params.height = target
                            footer.layoutParams = params
                            post { editText.notifyCursorNeedsScroll() }
                        }
                    }
                }
            }

            editText.onCursorNeedsScroll = { offset ->
                scrollView.post { ensureOffsetVisible(scrollView, editText, offset) }
            }

            scrollView
        },
        update = { scrollView ->
            val container = scrollView.getChildAt(0) as? LinearLayout ?: return@AndroidView
            val editText = container.getChildAt(0) as? CursorTrackingEditText ?: return@AndroidView

            // 主题换了颜色也要跟着换
            if (editText.currentTextColor != currentTextColor) {
                editText.setTextColor(currentTextColor)
            }

            // 字号变了也要跟着换（换算成像素比较，避免每次重组都重排文字）
            val expectedPx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP,
                fontSizeSp,
                editText.resources.displayMetrics,
            )
            if (kotlin.math.abs(editText.textSize - expectedPx) > 0.5f) {
                editText.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp)
            }

            // 只有“外部文本”和“控件里的文本”不一致时才回写内容。
            // 换文件时把光标放到开头；同一文件内的替换 / 换行符切换则尽量保住光标。
            val keyChanged = editText.documentKey != documentKey
            editText.documentKey = documentKey

            if (editText.text.toString() != text) {
                val oldSelection = editText.selectionEnd.coerceAtLeast(0)
                editText.setText(text)
                val target = if (keyChanged) 0 else oldSelection.coerceIn(0, text.length)
                editText.setSelection(target)
                editText.post { ensureOffsetVisible(scrollView, editText, target) }
            } else if (keyChanged) {
                editText.setSelection(0)
                scrollView.scrollTo(0, 0)
            }

            // 上层要求“把光标 / 选区放到这里”（查找跳转、替换后定位）。
            // 用控件自己的 tag 记住上一次处理过的 token，同一个请求只应用一次。
            val request = selectionRequest
            if (request != null && (editText.tag as? Int) != request.token) {
                editText.tag = request.token
                val length = editText.text.length
                val start = request.start.coerceIn(0, length)
                val end = request.end.coerceIn(0, length)
                editText.requestFocus()
                editText.setSelection(minOf(start, end), maxOf(start, end))
                editText.post { ensureOffsetVisible(scrollView, editText, end) }
            }
        },
    )
}
