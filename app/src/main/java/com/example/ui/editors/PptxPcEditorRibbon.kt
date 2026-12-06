package com.example.ui.editors

import androidx.annotation.Keep
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.rounded.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddBox
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.material.icons.rounded.FlipToFront
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatAlignJustify
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatClear
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.FormatColorText
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatLineSpacing
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.FormatPaint
import androidx.compose.material.icons.rounded.FormatShapes
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SaveAs
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.VerticalAlignCenter
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.util.AnimationPresetInfo
import com.example.data.util.EmuMetrics
import com.example.data.util.PptxAnimEffect
import com.example.data.util.PptxDeckDocument
import com.example.data.util.PptxDesignCatalog
import com.example.data.util.PptxElement
import com.example.data.util.PptxShapeElement
import com.example.data.util.PptxSlidePage
import com.example.data.util.PptxTransitionSpec
import com.example.ui.theme.SlideOrange
import kotlin.math.roundToInt

@Keep
enum class PptxPcRibbonTab(val labelVi: String) {
  FILE("File"),
  HOME("Home"),
  INSERT("Insert"),
  DESIGN("Design"),
  TRANSITIONS("Transitions"),
  ANIMATIONS("Animations"),
  SLIDE_SHOW("Slide Show"),
  VIEW("View"),
}

@Keep
data class PptxRibbonCallbacks(
  // File
  val onNewBlankDeck: () -> Unit,
  val onNewFromTemplate: () -> Unit,
  val onOpenPptx: () -> Unit,
  val onSave: () -> Unit,
  val onSaveAs: () -> Unit,
  val onExportPdf: () -> Unit,
  val onShowFileInfo: () -> Unit,
  // Home - Clipboard & Editing
  val onCut: () -> Unit,
  val onCopy: () -> Unit,
  val onPaste: () -> Unit,
  val onDuplicateElement: () -> Unit,
  val onToggleFormatPainter: () -> Unit,
  val onUndo: () -> Unit,
  val onRedo: () -> Unit,
  val onFindReplace: () -> Unit,
  // Home - Slides
  val onNewSlideWithLayout: () -> Unit,
  val onChangeSlideLayout: () -> Unit,
  val onDuplicateSlide: () -> Unit,
  val onDeleteSlide: () -> Unit,
  val onResetSlideLayout: () -> Unit,
  // Home - Font
  val onPickFontFamily: () -> Unit,
  val onChangeFontSizeDelta: (Float) -> Unit,
  val onToggleBold: () -> Unit,
  val onToggleItalic: () -> Unit,
  val onToggleUnderline: () -> Unit,
  val onToggleStrike: () -> Unit,
  val onToggleTextShadow: () -> Unit,
  val onPickFontColor: () -> Unit,
  val onPickHighlightColor: () -> Unit,
  val onCycleTextCase: () -> Unit,
  val onClearFormatting: () -> Unit,
  // Home - Paragraph
  val onToggleBullet: () -> Unit,
  val onToggleNumbering: () -> Unit,
  val onSetAlign: (String) -> Unit,
  val onCycleLineSpacing: () -> Unit,
  val onSetVerticalAlign: (String) -> Unit,
  val onIndentDelta: (Int) -> Unit,
  // Home - Drawing & Arrange
  val onQuickShape: (String) -> Unit,
  val onArrangeOrder: (String) -> Unit, // front, forward, backward, back
  val onAlignObject: (String) -> Unit, // left, centerH, right, top, centerV, bottom
  val onPickShapeFill: () -> Unit,
  val onPickShapeOutlineColor: () -> Unit,
  val onCycleOutlineWidth: () -> Unit,
  val onCycleOutlineDash: () -> Unit,
  val onToggleShapeShadow: () -> Unit,
  val onDeleteElement: () -> Unit,
  // Insert
  val onInsertTextBox: () -> Unit,
  val onInsertTable: () -> Unit,
  val onInsertPicture: () -> Unit,
  val onOpenShapeGallery: () -> Unit,
  val onInsertChart: () -> Unit,
  val onInsertVideo: () -> Unit,
  val onInsertAudio: () -> Unit,
  val onOpenHeaderFooter: () -> Unit,
  val onOpenHyperlink: () -> Unit,
  // Design
  val onApplyTheme: (themeId: String, variantIndex: Int) -> Unit,
  val onToggleSlideSize: (widescreen16x9: Boolean) -> Unit,
  val onOpenFormatBackground: () -> Unit,
  // Transitions & Animations
  val onUpdateTransition: (PptxTransitionSpec, Boolean) -> Unit,
  val onApplyTransitionAll: (PptxTransitionSpec) -> Unit,
  val onPreviewTransitionInline: () -> Unit,
  val onOpenTransitionSoundDialog: () -> Unit,
  val onOpenTransitionAdvanceTimerDialog: () -> Unit,
  val onSelectSpid: (String) -> Unit,
  val onApplyAnimPreset: (AnimationPresetInfo) -> Unit,
  val onOpenAddAnimationDialog: () -> Unit,
  val onUpdateActiveAnimEffect: (PptxAnimEffect) -> Unit,
  val onApplyTextSequenceByParagraph: () -> Unit,
  val onToggleAnimPane: () -> Unit,
  val onOpenTriggerDialog: () -> Unit,
  val onToggleAnimPainter: () -> Unit,
  val onMoveActiveAnimEffect: (delta: Int) -> Unit,
  val onOpenEffectOptionsDialog: () -> Unit,
  val onPreviewAnimationsInline: () -> Unit,
  // Slide Show
  val onStartFromBeginning: () -> Unit,
  val onStartFromCurrent: () -> Unit,
  val onToggleHideSlide: () -> Unit,
  val onOpenSlideshowSetup: () -> Unit,
  // View
  val onSetSlideSorterMode: (Boolean) -> Unit,
  val onToggleNotes: () -> Unit,
  val onToggleGridlines: () -> Unit,
  val onToggleGuides: () -> Unit,
  val onZoomDelta: (Float) -> Unit,
  val onZoomFit: () -> Unit,
)

/**
 * Full PC-style 8-Tab Collapsible PowerPoint Ribbon:
 * File | Home | Insert | Design | Transitions | Animations | Slide Show | View
 */
@Composable
fun PptxPcEditorRibbon(
  activeTab: PptxPcRibbonTab,
  isExpanded: Boolean,
  deck: PptxDeckDocument,
  slide: PptxSlidePage,
  selectedElement: PptxElement?,
  selectedEffectIndex: Int,
  hasClipboard: Boolean,
  isFormatPainterActive: Boolean,
  isAnimPainterActive: Boolean,
  canUndo: Boolean,
  canRedo: Boolean,
  isSlideSorterMode: Boolean,
  showNotes: Boolean,
  showGridlines: Boolean,
  showGuides: Boolean,
  showAnimPane: Boolean,
  zoomFactor: Float,
  onSelectTab: (PptxPcRibbonTab) -> Unit,
  onToggleExpand: () -> Unit,
  cb: PptxRibbonCallbacks,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 2.dp,
    modifier = modifier.fillMaxWidth().testTag("pptx_pc_8tab_ribbon"),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      // Tab Strip (8 PC Tabs + Collapse/Expand toggle)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .background(MaterialTheme.colorScheme.surfaceContainerLow),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        LazyRow(
          modifier = Modifier.weight(1f),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          items(PptxPcRibbonTab.entries) { tab ->
            val selected = isExpanded && activeTab == tab
            val isFile = tab == PptxPcRibbonTab.FILE
            Surface(
              onClick = { onSelectTab(tab) },
              shape = RoundedCornerShape(8.dp),
              color = when {
                selected -> SlideOrange
                isFile -> SlideOrange.copy(alpha = 0.14f)
                else -> Color.Transparent
              },
              modifier = Modifier.testTag("pptx_ribbon_tab_${tab.name.lowercase()}"),
            ) {
              Text(
                text = tab.labelVi,
                color = when {
                  selected -> Color.White
                  isFile -> SlideOrange
                  else -> MaterialTheme.colorScheme.onSurface
                },
                fontSize = 12.sp,
                fontWeight = if (selected || isFile) FontWeight.Bold else FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
              )
            }
          }
        }
        IconButton(
          onClick = onToggleExpand,
          modifier = Modifier.size(36.dp).testTag("pptx_ribbon_collapse_toggle"),
        ) {
          Icon(
            imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            contentDescription = if (isExpanded) "Thu gọn thanh Ribbon" else "Mở rộng thanh Ribbon",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

      // Active Ribbon Panel Content
      AnimatedVisibility(visible = isExpanded) {
        when (activeTab) {
          PptxPcRibbonTab.FILE -> FileRibbonContent(cb)
          PptxPcRibbonTab.HOME -> HomeRibbonContent(
            selectedElement = selectedElement,
            hasClipboard = hasClipboard,
            isFormatPainterActive = isFormatPainterActive,
            canUndo = canUndo,
            canRedo = canRedo,
            canDeleteSlide = deck.slides.size > 1,
            cb = cb,
          )
          PptxPcRibbonTab.INSERT -> InsertRibbonContent(hasSelection = selectedElement != null, cb = cb)
          PptxPcRibbonTab.DESIGN -> DesignRibbonContent(deck = deck, cb = cb)
          PptxPcRibbonTab.TRANSITIONS -> PptxTransitionsRibbonPanel(
            visible = true,
            transition = slide.transition,
            onUpdateTransition = cb.onUpdateTransition,
            onApplyToAll = cb.onApplyTransitionAll,
            onPreviewTransition = cb.onPreviewTransitionInline,
            onOpenSoundDialog = cb.onOpenTransitionSoundDialog,
            onOpenAdvanceTimerDialog = cb.onOpenTransitionAdvanceTimerDialog,
          )
          PptxPcRibbonTab.ANIMATIONS -> PptxAnimationsRibbonPanel(
            visible = true,
            slide = slide,
            selectedSpid = selectedElement?.spid,
            selectedEffectIndex = selectedEffectIndex,
            showAnimPane = showAnimPane,
            isAnimPainterActive = isAnimPainterActive,
            onSelectSpid = cb.onSelectSpid,
            onApplyPresetToSelected = cb.onApplyAnimPreset,
            onOpenAddAnimationDialog = cb.onOpenAddAnimationDialog,
            onUpdateActiveEffect = cb.onUpdateActiveAnimEffect,
            onApplyTextSequenceByParagraph = cb.onApplyTextSequenceByParagraph,
            onToggleAnimPane = cb.onToggleAnimPane,
            onOpenTriggerDialog = cb.onOpenTriggerDialog,
            onToggleAnimPainter = cb.onToggleAnimPainter,
            onMoveActiveEffect = cb.onMoveActiveAnimEffect,
            onOpenEffectOptionsDialog = cb.onOpenEffectOptionsDialog,
            onPreviewAll = cb.onPreviewAnimationsInline,
          )
          PptxPcRibbonTab.SLIDE_SHOW -> SlideShowRibbonContent(slide = slide, cb = cb)
          PptxPcRibbonTab.VIEW -> ViewRibbonContent(
            isSlideSorterMode = isSlideSorterMode,
            showNotes = showNotes,
            showGridlines = showGridlines,
            showGuides = showGuides,
            zoomFactor = zoomFactor,
            cb = cb,
          )
        }
      }
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
  }
}

@Composable
private fun FileRibbonContent(cb: PptxRibbonCallbacks) {
  RibbonActionRow {
    RibbonChipButton(Icons.Rounded.NoteAdd, "Tạo mới trống", onClick = cb.onNewBlankDeck, tag = "pptx_file_new_blank")
    RibbonChipButton(Icons.Rounded.Dashboard, "Tạo từ mẫu", onClick = cb.onNewFromTemplate, tag = "pptx_file_new_template")
    RibbonChipButton(Icons.Rounded.FolderOpen, "Mở .pptx", onClick = cb.onOpenPptx, tag = "pptx_file_open")
    RibbonDivider()
    RibbonChipButton(Icons.Rounded.Save, "Lưu (Save)", active = true, onClick = cb.onSave, tag = "pptx_file_save")
    RibbonChipButton(Icons.Rounded.SaveAs, "Lưu thành (Save As)", onClick = cb.onSaveAs, tag = "pptx_file_save_as")
    RibbonDivider()
    RibbonChipButton(Icons.Rounded.PictureAsPdf, "Xuất / In PDF", onClick = cb.onExportPdf, tag = "pptx_file_export_pdf")
    RibbonChipButton(Icons.Rounded.Info, "Thông tin tệp", onClick = cb.onShowFileInfo, tag = "pptx_file_info")
  }
}

@Composable
private fun HomeRibbonContent(
  selectedElement: PptxElement?,
  hasClipboard: Boolean,
  isFormatPainterActive: Boolean,
  canUndo: Boolean,
  canRedo: Boolean,
  canDeleteSlide: Boolean,
  cb: PptxRibbonCallbacks,
) {
  val selShape = selectedElement as? PptxShapeElement
  val firstRun = selShape?.paragraphs?.firstOrNull()?.runs?.firstOrNull()
  val firstPara = selShape?.paragraphs?.firstOrNull()
  val fontName = firstRun?.fontFamily?.take(12) ?: "Calibri"
  val fontSize = firstRun?.fontSizePt?.roundToInt() ?: 18

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .background(MaterialTheme.colorScheme.surfaceContainerLow)
      .padding(vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    // Row 1: Slides + Clipboard + Font
    RibbonActionRow {
      RibbonChipButton(Icons.Rounded.AddBox, "Slide mới", active = true, onClick = cb.onNewSlideWithLayout, tag = "pptx_home_new_slide")
      RibbonChipButton(Icons.Rounded.Dashboard, "Bố cục", onClick = cb.onChangeSlideLayout)
      RibbonChipButton(Icons.Rounded.ContentCopy, "Nhân bản Slide", onClick = cb.onDuplicateSlide)
      RibbonChipButton(Icons.Rounded.DeleteOutline, "Xóa Slide", enabled = canDeleteSlide, onClick = cb.onDeleteSlide)
      RibbonChipButton(Icons.Rounded.FormatClear, "Đặt lại", onClick = cb.onResetSlideLayout)
      RibbonDivider()
      RibbonIconChip(Icons.Rounded.ContentCut, "Cắt", enabled = selectedElement != null, onClick = cb.onCut)
      RibbonIconChip(Icons.Rounded.ContentCopy, "Chép", enabled = selectedElement != null, onClick = cb.onCopy)
      RibbonIconChip(Icons.Rounded.ContentPaste, "Dán", enabled = hasClipboard, onClick = cb.onPaste)
      RibbonIconChip(Icons.Rounded.Add, "Nhân đôi", enabled = selectedElement != null, onClick = cb.onDuplicateElement)
      RibbonIconChip(Icons.Rounded.FormatPaint, "Sao chép định dạng", active = isFormatPainterActive, enabled = selectedElement != null || isFormatPainterActive, onClick = cb.onToggleFormatPainter)
      RibbonDivider()
      // Font Picker + Size stepper
      RibbonChipButton(Icons.Rounded.Title, fontName, onClick = cb.onPickFontFamily, tag = "pptx_home_font_picker")
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 3.dp, vertical = 2.dp)) {
          Box(Modifier.size(26.dp).clip(CircleShape).clickable { cb.onChangeFontSizeDelta(-2f) }, contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Remove, contentDescription = "Giảm cỡ chữ", modifier = Modifier.size(14.dp))
          }
          Text("$fontSize", fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
          Box(Modifier.size(26.dp).clip(CircleShape).clickable { cb.onChangeFontSizeDelta(2f) }, contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Add, contentDescription = "Tăng cỡ chữ", modifier = Modifier.size(14.dp))
          }
        }
      }
      RibbonIconChip(Icons.Rounded.FormatBold, "Đậm", active = firstRun?.isBold == true, onClick = cb.onToggleBold)
      RibbonIconChip(Icons.Rounded.FormatItalic, "Nghiêng", active = firstRun?.isItalic == true, onClick = cb.onToggleItalic)
      RibbonIconChip(Icons.Rounded.FormatUnderlined, "Gạch chân", active = firstRun?.isUnderline == true, onClick = cb.onToggleUnderline)
      RibbonIconChip(Icons.Rounded.FormatStrikethrough, "Gạch ngang", active = firstRun?.isStrike == true, onClick = cb.onToggleStrike)
      RibbonChipButton(Icons.Rounded.TextFields, "Bóng chữ", active = firstRun?.hasShadow == true, onClick = cb.onToggleTextShadow)
      RibbonIconChip(Icons.Rounded.FormatColorText, "Màu chữ", onClick = cb.onPickFontColor)
      RibbonIconChip(Icons.Rounded.Highlight, "Tô sáng", onClick = cb.onPickHighlightColor)
      RibbonChipButton(Icons.Rounded.Title, "Aa", onClick = cb.onCycleTextCase)
      RibbonIconChip(Icons.Rounded.FormatClear, "Xóa định dạng", onClick = cb.onClearFormatting)
    }

    // Row 2: Paragraph + Drawing & Arrange + Editing
    RibbonActionRow {
      RibbonIconChip(Icons.AutoMirrored.Rounded.FormatListBulleted, "Đầu dòng", active = firstPara?.bulletChar != null, onClick = cb.onToggleBullet)
      RibbonIconChip(Icons.Rounded.FormatListNumbered, "Đánh số", active = firstPara?.autoNumType != null, onClick = cb.onToggleNumbering)
      RibbonIconChip(Icons.AutoMirrored.Rounded.FormatAlignLeft, "Căn trái", active = firstPara?.alignment == "left", onClick = { cb.onSetAlign("left") })
      RibbonIconChip(Icons.Rounded.FormatAlignCenter, "Căn giữa", active = firstPara?.alignment == "center", onClick = { cb.onSetAlign("center") })
      RibbonIconChip(Icons.AutoMirrored.Rounded.FormatAlignRight, "Căn phải", active = firstPara?.alignment == "right", onClick = { cb.onSetAlign("right") })
      RibbonIconChip(Icons.Rounded.FormatAlignJustify, "Căn đều", active = firstPara?.alignment == "justify", onClick = { cb.onSetAlign("justify") })
      RibbonIconChip(Icons.Rounded.FormatLineSpacing, "Giãn dòng", onClick = cb.onCycleLineSpacing)
      RibbonIconChip(Icons.Rounded.VerticalAlignTop, "Căn trên", active = selShape?.verticalAlign == "top", onClick = { cb.onSetVerticalAlign("top") })
      RibbonIconChip(Icons.Rounded.VerticalAlignCenter, "Căn giữa dọc", active = selShape?.verticalAlign == "middle", onClick = { cb.onSetVerticalAlign("middle") })
      RibbonIconChip(Icons.Rounded.VerticalAlignBottom, "Căn dưới", active = selShape?.verticalAlign == "bottom", onClick = { cb.onSetVerticalAlign("bottom") })
      RibbonIconChip(Icons.AutoMirrored.Rounded.FormatIndentDecrease, "Giảm thụt lề", onClick = { cb.onIndentDelta(-1) })
      RibbonIconChip(Icons.AutoMirrored.Rounded.FormatIndentIncrease, "Tăng thụt lề", onClick = { cb.onIndentDelta(1) })
      RibbonDivider()
      // Quick Shapes + Fill / Outline / Shadow / Arrange
      RibbonChipButton(Icons.Rounded.FormatShapes, "Chữ nhật", onClick = { cb.onQuickShape("rect") })
      RibbonChipButton(Icons.Rounded.FormatShapes, "Tròn", onClick = { cb.onQuickShape("ellipse") })
      RibbonChipButton(Icons.Rounded.FormatShapes, "Mũi tên", onClick = { cb.onQuickShape("rightArrow") })
      RibbonIconChip(Icons.Rounded.FormatColorFill, "Màu nền khối", enabled = selShape != null, onClick = cb.onPickShapeFill)
      RibbonIconChip(Icons.Rounded.BorderColor, "Màu viền", enabled = selShape != null, onClick = cb.onPickShapeOutlineColor)
      RibbonChipButton(Icons.Rounded.Straighten, "Độ dày viền", enabled = selShape != null, onClick = cb.onCycleOutlineWidth)
      RibbonChipButton(Icons.Rounded.Straighten, "Kiểu nét", enabled = selShape != null, onClick = cb.onCycleOutlineDash)
      RibbonChipButton(Icons.Rounded.Layers, "Đổ bóng", active = selShape?.hasShadow == true, enabled = selShape != null, onClick = cb.onToggleShapeShadow)
      RibbonDivider()
      RibbonIconChip(Icons.Rounded.FlipToFront, "Lên trên cùng", enabled = selectedElement != null, onClick = { cb.onArrangeOrder("front") })
      RibbonChipButton(Icons.Rounded.Layers, "Lên 1 lớp", enabled = selectedElement != null, onClick = { cb.onArrangeOrder("forward") })
      RibbonChipButton(Icons.Rounded.Layers, "Xuống 1 lớp", enabled = selectedElement != null, onClick = { cb.onArrangeOrder("backward") })
      RibbonIconChip(Icons.Rounded.FlipToBack, "Xuống dưới cùng", enabled = selectedElement != null, onClick = { cb.onArrangeOrder("back") })
      RibbonChipButton(Icons.Rounded.FormatAlignCenter, "Giữa ngang", enabled = selectedElement != null, onClick = { cb.onAlignObject("centerH") })
      RibbonChipButton(Icons.Rounded.VerticalAlignCenter, "Giữa dọc", enabled = selectedElement != null, onClick = { cb.onAlignObject("centerV") })
      RibbonChipButton(Icons.AutoMirrored.Rounded.FormatAlignLeft, "Mép trái", enabled = selectedElement != null, onClick = { cb.onAlignObject("left") })
      RibbonChipButton(Icons.AutoMirrored.Rounded.FormatAlignRight, "Mép phải", enabled = selectedElement != null, onClick = { cb.onAlignObject("right") })
      RibbonDivider()
      RibbonIconChip(Icons.AutoMirrored.Rounded.Undo, "Hoàn tác", enabled = canUndo, onClick = cb.onUndo)
      RibbonIconChip(Icons.AutoMirrored.Rounded.Redo, "Làm lại", enabled = canRedo, onClick = cb.onRedo)
      RibbonChipButton(Icons.Rounded.FindReplace, "Tìm & Thay thế", onClick = cb.onFindReplace)
      if (selectedElement != null) {
        RibbonChipButton(Icons.Rounded.DeleteOutline, "Xóa đối tượng", onClick = cb.onDeleteElement, tintOverride = Color(0xFFDC2626))
      }
    }
  }
}

@Composable
private fun InsertRibbonContent(hasSelection: Boolean, cb: PptxRibbonCallbacks) {
  RibbonActionRow {
    RibbonChipButton(Icons.Rounded.AddBox, "Slide mới", onClick = cb.onNewSlideWithLayout)
    RibbonChipButton(Icons.Rounded.TextFields, "Hộp văn bản", active = true, onClick = cb.onInsertTextBox, tag = "pptx_insert_textbox")
    RibbonChipButton(Icons.Rounded.TableChart, "Bảng (Table)", onClick = cb.onInsertTable, tag = "pptx_insert_table")
    RibbonChipButton(Icons.Rounded.Image, "Hình ảnh", onClick = cb.onInsertPicture, tag = "pptx_insert_image")
    RibbonChipButton(Icons.Rounded.Category, "Hình dạng (5 nhóm)", onClick = cb.onOpenShapeGallery, tag = "pptx_insert_shapes")
    RibbonChipButton(Icons.Rounded.BarChart, "Biểu đồ", onClick = cb.onInsertChart, tag = "pptx_insert_chart")
    RibbonDivider()
    RibbonChipButton(Icons.Rounded.Movie, "Video", onClick = cb.onInsertVideo, tag = "pptx_insert_video")
    RibbonChipButton(Icons.Rounded.Audiotrack, "Âm thanh", onClick = cb.onInsertAudio, tag = "pptx_insert_audio")
    RibbonDivider()
    RibbonChipButton(Icons.Rounded.Title, "Đầu/Chân trang & Số trang", onClick = cb.onOpenHeaderFooter, tag = "pptx_insert_header_footer")
    RibbonChipButton(Icons.Rounded.Link, "Liên kết (Hyperlink)", enabled = hasSelection, onClick = cb.onOpenHyperlink, tag = "pptx_insert_hyperlink")
  }
}

@Composable
private fun DesignRibbonContent(
  deck: PptxDeckDocument,
  cb: PptxRibbonCallbacks,
) {
  val activeTheme = PptxDesignCatalog.findTheme(deck.themeId)
  val is16x9 = deck.slideWidthEmu >= EmuMetrics.DEFAULT_WIDTH_16_9_EMU - 100000L

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .background(MaterialTheme.colorScheme.surfaceContainerLow)
      .padding(vertical = 6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    // Row 1: 8 PC Themes
    LazyRow(
      contentPadding = PaddingValues(horizontal = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      items(PptxDesignCatalog.THEMES, key = { it.id }) { theme ->
        val isSel = theme.id == deck.themeId
        val preview = theme.variants.first()
        Surface(
          onClick = { cb.onApplyTheme(theme.id, 0) },
          shape = RoundedCornerShape(10.dp),
          color = parseComposeColor(preview.bgHex, Color.White),
          border = BorderStroke(if (isSel) 2.dp else 1.dp, if (isSel) SlideOrange else MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.width(106.dp).testTag("pptx_theme_${theme.id}"),
        ) {
          Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              Box(Modifier.size(10.dp).clip(CircleShape).background(parseComposeColor(preview.accentHex, SlideOrange)))
              Box(Modifier.size(10.dp).clip(CircleShape).background(parseComposeColor(preview.accent2Hex, Color.Gray)))
              Box(Modifier.size(10.dp).clip(CircleShape).background(parseComposeColor(preview.titleHex, Color.Black)))
            }
            Text(
              text = theme.nameVi,
              color = parseComposeColor(preview.titleHex, Color.Black),
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }

    // Row 2: Color Variants + Slide Size + Format Background
    LazyRow(
      contentPadding = PaddingValues(horizontal = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      item {
        Text("Biến thể:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      itemsIndexed(activeTheme.variants) { idx, variant ->
        val isSel = idx == deck.variantIndex
        Surface(
          onClick = { cb.onApplyTheme(activeTheme.id, idx) },
          shape = RoundedCornerShape(8.dp),
          color = parseComposeColor(variant.bgHex, Color.White),
          border = BorderStroke(if (isSel) 2.dp else 1.dp, if (isSel) SlideOrange else MaterialTheme.colorScheme.outlineVariant),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(parseComposeColor(variant.accentHex, SlideOrange)))
            Text(variant.labelVi, color = parseComposeColor(variant.titleHex, Color.Black), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
          }
        }
      }
      item { RibbonDivider() }
      item {
        RibbonChipButton(Icons.Rounded.AspectRatio, "16:9", active = is16x9, onClick = { cb.onToggleSlideSize(true) })
      }
      item {
        RibbonChipButton(Icons.Rounded.AspectRatio, "4:3", active = !is16x9, onClick = { cb.onToggleSlideSize(false) })
      }
      item {
        RibbonChipButton(Icons.Rounded.Palette, "Định dạng nền", onClick = cb.onOpenFormatBackground, tag = "pptx_design_format_bg")
      }
    }
  }
}

@Composable
private fun SlideShowRibbonContent(
  slide: PptxSlidePage,
  cb: PptxRibbonCallbacks,
) {
  RibbonActionRow {
    RibbonChipButton(Icons.Rounded.Slideshow, "Từ đầu (From Beginning)", active = true, onClick = cb.onStartFromBeginning, tag = "pptx_show_from_start")
    RibbonChipButton(Icons.Rounded.PlayArrow, "Từ trang hiện tại", onClick = cb.onStartFromCurrent, tag = "pptx_show_from_current")
    RibbonDivider()
    RibbonChipButton(
      icon = if (slide.isHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
      label = if (slide.isHidden) "Hiện trang này" else "Ẩn trang này",
      active = slide.isHidden,
      onClick = cb.onToggleHideSlide,
      tag = "pptx_show_hide_slide",
    )
    RibbonChipButton(Icons.Rounded.Settings, "Thiết lập trình chiếu", onClick = cb.onOpenSlideshowSetup, tag = "pptx_show_setup")
  }
}

@Composable
private fun ViewRibbonContent(
  isSlideSorterMode: Boolean,
  showNotes: Boolean,
  showGridlines: Boolean,
  showGuides: Boolean,
  zoomFactor: Float,
  cb: PptxRibbonCallbacks,
) {
  RibbonActionRow {
    RibbonChipButton(Icons.Rounded.ViewAgenda, "Bình thường", active = !isSlideSorterMode, onClick = { cb.onSetSlideSorterMode(false) })
    RibbonChipButton(Icons.Rounded.GridView, "Sắp xếp trang (Sorter)", active = isSlideSorterMode, onClick = { cb.onSetSlideSorterMode(true) }, tag = "pptx_view_sorter")
    RibbonDivider()
    RibbonChipButton(Icons.Rounded.EditNote, "Ghi chú", active = showNotes, onClick = cb.onToggleNotes)
    RibbonChipButton(Icons.Rounded.GridOn, "Lưới (Gridlines)", active = showGridlines, onClick = cb.onToggleGridlines)
    RibbonChipButton(Icons.Rounded.Straighten, "Đường căn (Guides)", active = showGuides, onClick = cb.onToggleGuides)
    RibbonDivider()
    RibbonIconChip(Icons.Rounded.Remove, "Thu nhỏ", onClick = { cb.onZoomDelta(-0.15f) })
    Text("${(zoomFactor * 100f).roundToInt()}%", fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
    RibbonIconChip(Icons.Rounded.Add, "Phóng to", onClick = { cb.onZoomDelta(0.15f) })
    RibbonChipButton(Icons.Rounded.FitScreen, "Khớp cửa sổ", onClick = cb.onZoomFit)
  }
}

@Composable
private fun RibbonActionRow(content: @Composable () -> Unit) {
  LazyRow(
    modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow),
    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    item {
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        content()
      }
    }
  }
}

@Composable
private fun RibbonChipButton(
  icon: ImageVector,
  label: String,
  active: Boolean = false,
  enabled: Boolean = true,
  tintOverride: Color? = null,
  tag: String? = null,
  onClick: () -> Unit,
) {
  val bg = when {
    !enabled -> MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
    active -> SlideOrange.copy(alpha = 0.16f)
    else -> MaterialTheme.colorScheme.surface
  }
  val fg = when {
    !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    tintOverride != null -> tintOverride
    active -> SlideOrange
    else -> MaterialTheme.colorScheme.onSurface
  }
  val border = if (active && enabled) SlideOrange else MaterialTheme.colorScheme.outlineVariant
  Surface(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(8.dp),
    color = bg,
    border = BorderStroke(1.dp, border),
    modifier = if (tag != null) Modifier.testTag(tag) else Modifier,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(15.dp))
      Text(label, color = fg, fontSize = 11.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
    }
  }
}

@Composable
private fun RibbonIconChip(
  icon: ImageVector,
  description: String,
  active: Boolean = false,
  enabled: Boolean = true,
  onClick: () -> Unit,
) {
  val bg = when {
    !enabled -> MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
    active -> SlideOrange
    else -> MaterialTheme.colorScheme.surface
  }
  val fg = when {
    !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    active -> Color.White
    else -> MaterialTheme.colorScheme.onSurface
  }
  Surface(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(8.dp),
    color = bg,
    border = BorderStroke(1.dp, if (active && enabled) SlideOrange else MaterialTheme.colorScheme.outlineVariant),
  ) {
    Box(modifier = Modifier.size(32.dp), contentAlignment = Alignment.Center) {
      Icon(icon, contentDescription = description, tint = fg, modifier = Modifier.size(16.dp))
    }
  }
}

@Composable
private fun RibbonDivider() {
  Box(
    modifier = Modifier
      .padding(horizontal = 2.dp)
      .width(1.dp)
      .height(22.dp)
      .background(MaterialTheme.colorScheme.outlineVariant),
  )
}
