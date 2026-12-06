package com.example.ui.editors

import androidx.annotation.Keep
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.FormatPaint
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.util.AnimationEffectOptionChoice
import com.example.data.util.AnimationGroup
import com.example.data.util.AnimationPresetInfo
import com.example.data.util.PptxAnimEffect
import com.example.data.util.PptxEffectsCatalog
import com.example.data.util.PptxShapeElement
import com.example.data.util.PptxSlidePage
import com.example.data.util.PptxSlideTimeline
import com.example.data.util.PptxTransitionSpec
import com.example.data.util.TransitionGroup
import com.example.ui.theme.SlideOrange
import java.util.Locale

@Keep
enum class PptxNormalRibbonTab {
  NONE,
  TRANSITIONS,
  ANIMATIONS,
}

@Composable
fun PptxEffectsRibbonSwitcher(
  activeTab: PptxNormalRibbonTab,
  slide: PptxSlidePage?,
  showAnimPane: Boolean,
  showAnimBadges: Boolean,
  onSelectTab: (PptxNormalRibbonTab) -> Unit,
  onToggleAnimPane: () -> Unit,
  onToggleAnimBadges: () -> Unit,
  onQuickPreview: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val trLabel = slide?.transition?.let { PptxEffectsCatalog.labelForTransition(it.type) } ?: "Không có"
  val animCount = slide?.timeline?.flattenedMainEffects()?.size ?: 0

  Surface(
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 1.dp,
    modifier = modifier.fillMaxWidth(),
  ) {
    Column {
      LazyRow(
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        item {
          RibbonTabPill(
            label = "Chuyển trang",
            badgeText = if (slide?.transition?.type != null && slide.transition.type != "none") trLabel else null,
            icon = Icons.Rounded.AutoAwesome,
            selected = activeTab == PptxNormalRibbonTab.TRANSITIONS,
            onClick = {
              onSelectTab(
                if (activeTab == PptxNormalRibbonTab.TRANSITIONS) PptxNormalRibbonTab.NONE
                else PptxNormalRibbonTab.TRANSITIONS
              )
            },
            tag = "pptx_ribbon_transitions_tab",
          )
        }
        item {
          RibbonTabPill(
            label = "Hoạt họa",
            badgeText = if (animCount > 0) animCount.toString() else null,
            icon = Icons.Rounded.Animation,
            selected = activeTab == PptxNormalRibbonTab.ANIMATIONS,
            onClick = {
              onSelectTab(
                if (activeTab == PptxNormalRibbonTab.ANIMATIONS) PptxNormalRibbonTab.NONE
                else PptxNormalRibbonTab.ANIMATIONS
              )
            },
            tag = "pptx_ribbon_animations_tab",
          )
        }
        item {
          RibbonTabPill(
            label = "Ngăn Hoạt họa",
            badgeText = null,
            icon = Icons.AutoMirrored.Rounded.List,
            selected = showAnimPane,
            onClick = onToggleAnimPane,
            tag = "pptx_ribbon_anim_pane_toggle",
          )
        }
        item {
          RibbonTabPill(
            label = "Nhãn số",
            badgeText = null,
            icon = Icons.Rounded.Tag,
            selected = showAnimBadges,
            onClick = onToggleAnimBadges,
            tag = "pptx_ribbon_badges_toggle",
          )
        }
        item {
          Surface(
            onClick = onQuickPreview,
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFF16A34A).copy(alpha = 0.12f),
            border = BorderStroke(1.dp, Color(0xFF16A34A).copy(alpha = 0.4f)),
            modifier = Modifier.testTag("pptx_ribbon_quick_preview"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(Icons.Rounded.PlayArrow, contentDescription = "Xem trước", tint = Color(0xFF15803D), modifier = Modifier.size(16.dp))
              Text("Xem trước", color = Color(0xFF15803D), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
          }
        }
      }
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    }
  }
}

@Composable
private fun RibbonTabPill(
  label: String,
  badgeText: String?,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  selected: Boolean,
  onClick: () -> Unit,
  tag: String,
) {
  val bg = if (selected) SlideOrange.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerLow
  val fg = if (selected) SlideOrange else MaterialTheme.colorScheme.onSurfaceVariant
  val border = if (selected) SlideOrange.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant

  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(10.dp),
    color = bg,
    border = BorderStroke(1.dp, border),
    modifier = Modifier.testTag(tag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(15.dp))
      Text(label, color = fg, fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
      if (!badgeText.isNullOrBlank()) {
        Surface(shape = RoundedCornerShape(6.dp), color = SlideOrange) {
          Text(
            text = badgeText.take(12),
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
          )
        }
      }
    }
  }
}

/**
 * Full 100% Microsoft PowerPoint PC "Chuyển trang (Transitions)" Ribbon Panel:
 * Group 1: Xem trước (Preview inline on editor stage)
 * Group 2: Thư viện chuyển trang — 3 PC categories: Tinh tế (15), Hấp dẫn (26), Nội dung động (7)
 * Group 3: Tùy chọn hiệu ứng (Effect Options — dynamic per active transition)
 * Group 4: Thời gian (Timing) — Âm thanh (15 offline + device audio), Thời lượng (0.25s..10.00s),
 *          Áp dụng cho tất cả, Chuyển slide (Khi nhấp chuột + Sau mm:ss.ms)
 */
@Composable
fun PptxTransitionsRibbonPanel(
  visible: Boolean,
  transition: PptxTransitionSpec,
  onUpdateTransition: (PptxTransitionSpec, Boolean) -> Unit,
  onApplyToAll: (PptxTransitionSpec) -> Unit,
  onPreviewTransition: () -> Unit,
  onOpenSoundDialog: () -> Unit = {},
  onOpenAdvanceTimerDialog: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  AnimatedVisibility(visible = visible, modifier = modifier) {
    val activePreset = remember(transition.type) { PptxEffectsCatalog.findTransition(transition.type) }
    var selectedGroup by remember(activePreset.group) { mutableStateOf(activePreset.group) }
    val groupItems = remember(selectedGroup) {
      PptxEffectsCatalog.TRANSITIONS.filter { it.group == selectedGroup }
    }
    val soundLabel = remember(transition.soundPreset, transition.soundMediaFileName) {
      PptxEffectsCatalog.labelForSound(transition.soundPreset, transition.soundMediaFileName)
    }

    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        // Row 1: Preview + 3 PC Transition Groups
        LazyRow(
          contentPadding = PaddingValues(horizontal = 10.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          item {
            Surface(
              onClick = onPreviewTransition,
              shape = RoundedCornerShape(8.dp),
              color = Color(0xFF16A34A),
              modifier = Modifier.testTag("pptx_tr_preview_btn"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Xem trước", tint = Color.White, modifier = Modifier.size(16.dp))
                Text("Xem trước", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
              }
            }
          }
          items(TransitionGroup.entries) { grp ->
            val count = PptxEffectsCatalog.TRANSITIONS.count { it.group == grp }
            FilterChip(
              selected = selectedGroup == grp,
              onClick = { selectedGroup = grp },
              label = { Text("${grp.labelVi} ($count)", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = SlideOrange,
                selectedLabelColor = Color.White,
              ),
              modifier = Modifier.height(31.dp).testTag("pptx_tr_group_${grp.name.lowercase()}"),
            )
          }
        }

        // Row 2: Visual Transition Gallery Cards (iconGlyph + clear Vietnamese/English name)
        LazyRow(
          contentPadding = PaddingValues(horizontal = 10.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          items(groupItems, key = { it.type }) { preset ->
            val isSel = transition.type.equals(preset.type, ignoreCase = true) ||
              preset.aliasTypes.any { it.equals(transition.type, ignoreCase = true) }
            Surface(
              onClick = {
                val defOpt = preset.options.firstOrNull()
                val updated = transition.copy(
                  type = defOpt?.overrideType ?: preset.type,
                  dir = defOpt?.dir ?: "",
                  orient = defOpt?.orient ?: "",
                  inOut = defOpt?.inOut ?: "",
                  thruBlk = defOpt?.thruBlk ?: false,
                  spokes = defOpt?.spokes ?: 1,
                  morphOption = defOpt?.morphOption ?: "",
                  durationMs = if (preset.type == "none") 0 else preset.defaultDurMs,
                )
                onUpdateTransition(updated, preset.type != "none")
              },
              shape = RoundedCornerShape(10.dp),
              color = if (isSel) SlideOrange else MaterialTheme.colorScheme.surface,
              border = BorderStroke(if (isSel) 1.5.dp else 1.dp, if (isSel) SlideOrange else MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.testTag("pptx_tr_preset_${preset.type}"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                Text(
                  text = preset.iconGlyph,
                  fontSize = 13.sp,
                  color = if (isSel) Color.White else SlideOrange,
                )
                Text(
                  text = preset.labelVi,
                  color = if (isSel) Color.White else MaterialTheme.colorScheme.onSurface,
                  fontSize = 11.sp,
                  fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                  maxLines = 1,
                )
              }
            }
          }
        }

        // Row 3: Dynamic Effect Options (only when active transition has options)
        if (activePreset.options.isNotEmpty()) {
          LazyRow(
            contentPadding = PaddingValues(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            item {
              Text(
                text = "Tùy chọn hiệu ứng:",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            items(activePreset.options) { opt ->
              val matches = (opt.overrideType == null || transition.type.equals(opt.overrideType, ignoreCase = true)) &&
                transition.dir == opt.dir &&
                transition.orient == opt.orient &&
                transition.inOut == opt.inOut &&
                transition.thruBlk == opt.thruBlk &&
                (opt.spokes <= 1 || transition.spokes == opt.spokes) &&
                (opt.morphOption.isEmpty() || transition.morphOption == opt.morphOption)
              Surface(
                onClick = {
                  onUpdateTransition(
                    transition.copy(
                      type = opt.overrideType ?: transition.type,
                      dir = opt.dir,
                      orient = opt.orient,
                      inOut = opt.inOut,
                      thruBlk = opt.thruBlk,
                      spokes = opt.spokes,
                      morphOption = opt.morphOption,
                    ),
                    true,
                  )
                },
                shape = RoundedCornerShape(8.dp),
                color = if (matches) SlideOrange.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, if (matches) SlideOrange else MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.testTag("pptx_tr_opt_${opt.labelVi.hashCode()}"),
              ) {
                Text(
                  text = opt.labelVi,
                  color = if (matches) SlideOrange else MaterialTheme.colorScheme.onSurface,
                  fontSize = 11.sp,
                  fontWeight = if (matches) FontWeight.Bold else FontWeight.Normal,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                )
              }
            }
          }
        }

        // Row 4: Timing Group (Sound, Duration 0.25s..10.00s, Apply To All, On Mouse Click, After mm:ss.ms)
        LazyRow(
          contentPadding = PaddingValues(horizontal = 10.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          // Sound button
          item {
            val hasSound = !transition.soundPreset.isNullOrBlank() || !transition.soundMediaFileName.isNullOrBlank()
            Surface(
              onClick = onOpenSoundDialog,
              shape = RoundedCornerShape(8.dp),
              color = if (hasSound) SlideOrange.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, if (hasSound) SlideOrange else MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.testTag("pptx_tr_sound_btn"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Âm thanh", modifier = Modifier.size(14.dp), tint = SlideOrange)
                Text(soundLabel.substringBefore(" ("), fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
              }
            }
          }

          // Duration Stepper (0.25s .. 10.00s, step 0.25s)
          item {
            CompactSecondsStepper(
              prefix = "⏱",
              valueMs = transition.durationMs.coerceIn(0, 10000),
              minMs = 250,
              maxMs = 10000,
              stepMs = 250,
              onChange = { nextDur -> onUpdateTransition(transition.copy(durationMs = nextDur), false) },
              tagPrefix = "pptx_tr_dur",
            )
          }

          // Apply To All
          item {
            Surface(
              onClick = { onApplyToAll(transition) },
              shape = RoundedCornerShape(8.dp),
              color = MaterialTheme.colorScheme.primaryContainer,
              modifier = Modifier.testTag("pptx_tr_apply_all_btn"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(Icons.Rounded.DoneAll, contentDescription = "Áp dụng cho tất cả", tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(14.dp))
                Text("Áp dụng cho tất cả", color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 11.sp, fontWeight = FontWeight.Bold)
              }
            }
          }

          // On Mouse Click checkbox pill
          item {
            Surface(
              onClick = { onUpdateTransition(transition.copy(advClick = !transition.advClick), false) },
              shape = RoundedCornerShape(8.dp),
              color = if (transition.advClick) SlideOrange.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, if (transition.advClick) SlideOrange else MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.testTag("pptx_tr_adv_click_toggle"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  imageVector = if (transition.advClick) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                  contentDescription = "Khi nhấp chuột",
                  tint = if (transition.advClick) SlideOrange else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(15.dp),
                )
                Text("Khi nhấp chuột", fontSize = 11.sp, fontWeight = FontWeight.Medium)
              }
            }
          }

          // After mm:ss.ms checkbox + timer picker
          item {
            val advMs = transition.advTmMs
            val hasAfter = advMs != null && advMs > 0
            Surface(
              onClick = onOpenAdvanceTimerDialog,
              shape = RoundedCornerShape(8.dp),
              color = if (hasAfter) SlideOrange.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, if (hasAfter) SlideOrange else MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.testTag("pptx_tr_adv_after_btn"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  imageVector = if (hasAfter) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                  contentDescription = "Sau khoảng thời gian",
                  tint = if (hasAfter) SlideOrange else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(15.dp),
                )
                Text(
                  text = if (hasAfter) "Sau: ${formatAdvanceTimerMmSsMs(advMs)}" else "Sau: Tắt",
                  fontSize = 11.sp,
                  fontWeight = if (hasAfter) FontWeight.Bold else FontWeight.Medium,
                  color = if (hasAfter) SlideOrange else MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
        }
      }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
  }
}

/**
 * Full 100% Microsoft PowerPoint PC "Hoạt họa (Animations)" Ribbon Panel (5 PC Groups):
 * 1. Preview (Xem trước inline on editor stage)
 * 2. Animation Gallery (4 color-coded groups: Entrance Green, Emphasis Amber, Exit Red, Motion Paths Purple + Custom Path)
 * 3. Effect Options (Dynamic directions/scales/rotations/colors + Text Sequence: As One / All at Once / By Paragraph / By Word / By Letter)
 * 4. Advanced Animation (Add Animation, Animation Pane, Trigger, Animation Painter)
 * 5. Timing (Start: On Click / With Previous / After Previous, Duration 0.25s..10s, Delay 0s..10s, Move Earlier / Move Later, Effect Options Dialog)
 */
@Composable
fun PptxAnimationsRibbonPanel(
  visible: Boolean,
  slide: PptxSlidePage?,
  selectedSpid: String?,
  selectedEffectIndex: Int,
  showAnimPane: Boolean,
  isAnimPainterActive: Boolean,
  onSelectSpid: (String) -> Unit,
  onApplyPresetToSelected: (AnimationPresetInfo) -> Unit,
  onOpenAddAnimationDialog: () -> Unit,
  onUpdateActiveEffect: (PptxAnimEffect) -> Unit,
  onApplyTextSequenceByParagraph: () -> Unit,
  onToggleAnimPane: () -> Unit,
  onOpenTriggerDialog: () -> Unit,
  onToggleAnimPainter: () -> Unit,
  onMoveActiveEffect: (delta: Int) -> Unit,
  onOpenEffectOptionsDialog: () -> Unit,
  onPreviewAll: () -> Unit,
  modifier: Modifier = Modifier,
) {
  AnimatedVisibility(visible = visible && slide != null, modifier = modifier) {
    if (slide == null) return@AnimatedVisibility
    var selectedGroup by remember { mutableStateOf(AnimationGroup.ENTRANCE) }
    val groupPresets = remember(selectedGroup) {
      PptxEffectsCatalog.ANIMATIONS.filter { it.group == selectedGroup }
    }
    val selectableElements = remember(slide) {
      slide.elements.filter { it.spid.isNotBlank() }
    }
    val activeSpid = selectedSpid?.takeIf { sp -> selectableElements.any { it.spid == sp } }
    val activeElement = remember(selectableElements, activeSpid) {
      selectableElements.firstOrNull { it.spid == activeSpid }
    }
    val flatEffects = remember(slide.timeline) { slide.timeline.flattenedMainEffects() }
    val totalEffectCount = flatEffects.size + slide.timeline.triggers.sumOf { t -> t.steps.sumOf { it.effects.size } }

    // Resolve currently focused effect for Effect Options & Timing rows
    val activeFxIdx = remember(flatEffects, selectedEffectIndex, activeSpid) {
      when {
        selectedEffectIndex in flatEffects.indices && (activeSpid == null || flatEffects[selectedEffectIndex].spid == activeSpid) -> selectedEffectIndex
        activeSpid != null -> flatEffects.indexOfLast { it.spid == activeSpid }
        else -> -1
      }
    }
    val activeEffect = flatEffects.getOrNull(activeFxIdx)
    val dynamicOpts = remember(activeEffect) {
      if (activeEffect != null) PptxEffectsCatalog.animationEffectOptionsFor(activeEffect) else emptyList()
    }
    val hasMultiParagraphText = (activeElement as? PptxShapeElement)?.paragraphs?.count { p ->
      p.runs.any { it.text.isNotBlank() }
    }?.let { it > 1 } == true

    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        // Row 1: Group 1 Preview + Target Object Selector Strip + Status hint
        LazyRow(
          contentPadding = PaddingValues(horizontal = 10.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          item {
            Surface(
              onClick = onPreviewAll,
              shape = RoundedCornerShape(8.dp),
              color = Color(0xFF16A34A),
              modifier = Modifier.testTag("pptx_anim_preview_all_btn"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Xem trước", tint = Color.White, modifier = Modifier.size(15.dp))
                Text("Xem trước", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
              }
            }
          }
          item {
            Text("Đối tượng:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          if (selectableElements.isEmpty()) {
            item {
              Text("Chưa có đối tượng trên trang", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          } else {
            items(selectableElements, key = { it.spid }) { el ->
              val isSel = el.spid == activeSpid
              Surface(
                onClick = { onSelectSpid(el.spid) },
                shape = RoundedCornerShape(8.dp),
                color = if (isSel) SlideOrange.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, if (isSel) SlideOrange else MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.testTag("pptx_anim_target_${el.spid}"),
              ) {
                Text(
                  text = PptxEffectsCatalog.objectDisplayName(el),
                  color = if (isSel) SlideOrange else MaterialTheme.colorScheme.onSurface,
                  fontSize = 11.sp,
                  fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                )
              }
            }
          }
        }

        // Row 2: Group 2 — 4 Color-Coded Animation Category Tabs + Advanced Animation buttons
        LazyRow(
          contentPadding = PaddingValues(horizontal = 10.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          items(AnimationGroup.entries) { grp ->
            val grpColor = Color(grp.badgeHex)
            val isSel = selectedGroup == grp
            Surface(
              onClick = { selectedGroup = grp },
              shape = RoundedCornerShape(8.dp),
              color = if (isSel) grpColor else MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, if (isSel) grpColor else MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.testTag("pptx_anim_group_${grp.name.lowercase()}"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (isSel) Color.White else grpColor))
                Text(grp.labelVi, color = if (isSel) Color.White else MaterialTheme.colorScheme.onSurface, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
              }
            }
          }

          // Group 4: Advanced Animation tools right here for quick PC access
          item {
            Box(Modifier.padding(horizontal = 2.dp).width(1.dp).height(20.dp).background(MaterialTheme.colorScheme.outlineVariant))
          }
          item {
            val enabled = activeSpid != null
            Surface(
              onClick = onOpenAddAnimationDialog,
              enabled = enabled,
              shape = RoundedCornerShape(8.dp),
              color = if (enabled) SlideOrange.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
              border = BorderStroke(1.dp, if (enabled) SlideOrange else MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.testTag("pptx_anim_add_animation_btn"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(Icons.Rounded.AddCircleOutline, contentDescription = "Thêm hoạt họa", tint = if (enabled) SlideOrange else Color.Gray, modifier = Modifier.size(14.dp))
                Text("Thêm hoạt họa", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (enabled) SlideOrange else Color.Gray)
              }
            }
          }
          item {
            Surface(
              onClick = onToggleAnimPane,
              shape = RoundedCornerShape(8.dp),
              color = if (showAnimPane) SlideOrange else MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, if (showAnimPane) SlideOrange else MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.testTag("pptx_anim_pane_btn"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  Icons.AutoMirrored.Rounded.List,
                  contentDescription = "Ngăn Hoạt họa",
                  tint = if (showAnimPane) Color.White else MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.size(14.dp),
                )
                Text(
                  text = if (totalEffectCount > 0) "Ngăn Hoạt họa ($totalEffectCount)" else "Ngăn Hoạt họa",
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  color = if (showAnimPane) Color.White else MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
          item {
            val canTrigger = activeEffect != null
            Surface(
              onClick = onOpenTriggerDialog,
              enabled = canTrigger,
              shape = RoundedCornerShape(8.dp),
              color = if (canTrigger) Color(0xFF7C3AED).copy(alpha = 0.13f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
              border = BorderStroke(1.dp, if (canTrigger) Color(0xFF7C3AED) else MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.testTag("pptx_anim_trigger_btn"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                Icon(Icons.Rounded.Bolt, contentDescription = "Kích hoạt", tint = if (canTrigger) Color(0xFF7C3AED) else Color.Gray, modifier = Modifier.size(14.dp))
                Text("Kích hoạt", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (canTrigger) Color(0xFF7C3AED) else Color.Gray)
              }
            }
          }
          item {
            val canPaint = activeSpid != null || isAnimPainterActive
            Surface(
              onClick = onToggleAnimPainter,
              enabled = canPaint,
              shape = RoundedCornerShape(8.dp),
              color = if (isAnimPainterActive) SlideOrange else MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, if (isAnimPainterActive) SlideOrange else MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.testTag("pptx_anim_painter_btn"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  Icons.Rounded.FormatPaint,
                  contentDescription = "Sao chép hoạt họa",
                  tint = if (isAnimPainterActive) Color.White else if (canPaint) MaterialTheme.colorScheme.onSurface else Color.Gray,
                  modifier = Modifier.size(14.dp),
                )
                Text(
                  text = if (isAnimPainterActive) "Chạm đối tượng đích..." else "Sao chép hoạt họa",
                  fontSize = 11.sp,
                  fontWeight = if (isAnimPainterActive) FontWeight.Bold else FontWeight.Medium,
                  color = if (isAnimPainterActive) Color.White else if (canPaint) MaterialTheme.colorScheme.onSurface else Color.Gray,
                )
              }
            }
          }
        }

        // Row 3: Scrollable Presets in Selected Group (disabled hint when no object selected)
        if (activeSpid == null) {
          Text(
            text = "Chạm chọn một đối tượng trên slide (hoặc chọn ở hàng Đối tượng trên) để gán hoạt họa.",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
          )
        } else {
          LazyRow(
            contentPadding = PaddingValues(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            items(groupPresets, key = { it.id }) { preset ->
              val accent = Color(preset.group.badgeHex)
              val isActivePreset = activeEffect != null &&
                !preset.isNoneRemover &&
                activeEffect.presetClass == preset.presetClass &&
                activeEffect.presetId == preset.presetId
              Surface(
                onClick = { onApplyPresetToSelected(preset) },
                shape = RoundedCornerShape(10.dp),
                color = if (isActivePreset) accent else MaterialTheme.colorScheme.surface,
                border = BorderStroke(if (isActivePreset) 1.5.dp else 1.dp, if (isActivePreset) accent else accent.copy(alpha = 0.45f)),
                modifier = Modifier.testTag("pptx_anim_preset_${preset.id}"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                  if (preset.isCustomPath) {
                    Icon(Icons.Rounded.Draw, contentDescription = null, tint = if (isActivePreset) Color.White else accent, modifier = Modifier.size(14.dp))
                  } else {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(if (isActivePreset) Color.White else accent))
                  }
                  Text(
                    text = preset.labelVi,
                    fontSize = 11.sp,
                    fontWeight = if (isActivePreset) FontWeight.Bold else FontWeight.Medium,
                    color = if (isActivePreset) Color.White else MaterialTheme.colorScheme.onSurface,
                  )
                }
              }
            }
          }
        }

        // Row 4: Group 3 — Effect Options (Dynamic directions/scale/spin/color + Text Sequence)
        if (activeEffect != null) {
          LazyRow(
            contentPadding = PaddingValues(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (dynamicOpts.isNotEmpty()) {
              item {
                Text("Tùy chọn:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              items(dynamicOpts, key = { it.id }) { opt ->
                val isMatch = matchesAnimOption(activeEffect, opt)
                Surface(
                  onClick = { onUpdateActiveEffect(applyAnimOption(activeEffect, opt)) },
                  shape = RoundedCornerShape(8.dp),
                  color = if (isMatch) SlideOrange.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                  border = BorderStroke(1.dp, if (isMatch) SlideOrange else MaterialTheme.colorScheme.outlineVariant),
                  modifier = Modifier.testTag("pptx_anim_opt_${opt.id}"),
                ) {
                  Text(
                    text = opt.labelVi,
                    color = if (isMatch) SlideOrange else MaterialTheme.colorScheme.onSurface,
                    fontSize = 11.sp,
                    fontWeight = if (isMatch) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                  )
                }
              }
              item {
                Box(Modifier.padding(horizontal = 2.dp).width(1.dp).height(18.dp).background(MaterialTheme.colorScheme.outlineVariant))
              }
            }

            // Text Sequence options
            item {
              Text("Văn bản:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
              val isWhole = activeEffect.iterateType == null && activeEffect.paraStart == null
              SmallOptionPill(
                label = "Cả khối",
                selected = isWhole,
                onClick = { onUpdateActiveEffect(activeEffect.copy(iterateType = null, iterateDelayPct = 0f, paraStart = null, paraEnd = null)) },
              )
            }
            if (hasMultiParagraphText) {
              item {
                val isByPara = activeEffect.paraStart != null
                SmallOptionPill(
                  label = "Từng đoạn",
                  selected = isByPara,
                  onClick = onApplyTextSequenceByParagraph,
                )
              }
            }
            item {
              SmallOptionPill(
                label = "Từng từ",
                selected = activeEffect.iterateType == "wd",
                onClick = { onUpdateActiveEffect(activeEffect.copy(iterateType = "wd", iterateDelayPct = 0.14f)) },
              )
            }
            item {
              SmallOptionPill(
                label = "Từng ký tự",
                selected = activeEffect.iterateType == "lt",
                onClick = { onUpdateActiveEffect(activeEffect.copy(iterateType = "lt", iterateDelayPct = 0.08f)) },
              )
            }
          }

          // Row 5: Group 5 — Timing (Start, Duration, Delay, Reorder Earlier/Later, Advanced Options ⚙)
          LazyRow(
            contentPadding = PaddingValues(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            item {
              val (trigIcon, trigLabel) = when (activeEffect.triggerType) {
                "with" -> Icons.Rounded.Link to "Cùng trước"
                "after" -> Icons.Rounded.Schedule to "Sau trước"
                else -> Icons.Rounded.TouchApp to "Khi nhấp"
              }
              Surface(
                onClick = {
                  val nextTrig = when (activeEffect.triggerType) {
                    "click" -> "with"
                    "with" -> "after"
                    else -> "click"
                  }
                  onUpdateActiveEffect(activeEffect.copy(triggerType = nextTrig))
                },
                shape = RoundedCornerShape(8.dp),
                color = SlideOrange.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, SlideOrange),
                modifier = Modifier.testTag("pptx_anim_timing_start_btn"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(trigIcon, contentDescription = trigLabel, tint = SlideOrange, modifier = Modifier.size(14.dp))
                  Text("Bắt đầu: $trigLabel", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = SlideOrange)
                }
              }
            }

            item {
              CompactSecondsStepper(
                prefix = "T",
                valueMs = activeEffect.durMs.coerceIn(250, 10000),
                minMs = 250,
                maxMs = 10000,
                stepMs = 250,
                onChange = { onUpdateActiveEffect(activeEffect.copy(durMs = it)) },
                tagPrefix = "pptx_anim_dur",
              )
            }

            item {
              CompactSecondsStepper(
                prefix = "Trễ",
                valueMs = activeEffect.delayMs.coerceIn(0, 10000),
                minMs = 0,
                maxMs = 10000,
                stepMs = 250,
                onChange = { onUpdateActiveEffect(activeEffect.copy(delayMs = it)) },
                tagPrefix = "pptx_anim_delay",
              )
            }

            item {
              val canEarlier = activeFxIdx > 0
              Surface(
                onClick = { onMoveActiveEffect(-1) },
                enabled = canEarlier,
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.testTag("pptx_anim_move_earlier"),
              ) {
                Row(modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                  Icon(Icons.Rounded.ArrowUpward, contentDescription = "Lên trước", modifier = Modifier.size(14.dp))
                  Text("Lên", fontSize = 11.sp)
                }
              }
            }

            item {
              val canLater = activeFxIdx in 0 until flatEffects.lastIndex
              Surface(
                onClick = { onMoveActiveEffect(1) },
                enabled = canLater,
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.testTag("pptx_anim_move_later"),
              ) {
                Row(modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                  Icon(Icons.Rounded.ArrowDownward, contentDescription = "Xuống sau", modifier = Modifier.size(14.dp))
                  Text("Xuống", fontSize = 11.sp)
                }
              }
            }

            item {
              Surface(
                onClick = onOpenEffectOptionsDialog,
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.testTag("pptx_anim_advanced_options_btn"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(Icons.Rounded.Tune, contentDescription = "Tùy chọn nâng cao", tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(14.dp))
                  Text("Tùy chọn nâng cao", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
              }
            }
          }
        }
      }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
  }
}

private fun matchesAnimOption(fx: PptxAnimEffect, opt: AnimationEffectOptionChoice): Boolean {
  if (opt.motionPath != null) return fx.motionPath == opt.motionPath
  if (opt.autoRotatePath != null) return fx.autoRotatePath == opt.autoRotatePath
  if (opt.rotByDeg != null) return fx.rotByDeg == opt.rotByDeg
  if (opt.scaleByX != null) return fx.scaleByX == opt.scaleByX
  if (opt.colorToHex != null) return fx.colorToHex.equals(opt.colorToHex, ignoreCase = true)
  if (opt.filterName != null) return fx.filterName.equals(opt.filterName, ignoreCase = true)
  if (opt.presetSubtype != null) return fx.presetSubtype == opt.presetSubtype
  return false
}

private fun applyAnimOption(fx: PptxAnimEffect, opt: AnimationEffectOptionChoice): PptxAnimEffect {
  return fx.copy(
    presetSubtype = opt.presetSubtype ?: fx.presetSubtype,
    filterName = opt.filterName ?: fx.filterName,
    rotByDeg = opt.rotByDeg ?: fx.rotByDeg,
    scaleByX = opt.scaleByX ?: fx.scaleByX,
    scaleByY = opt.scaleByY ?: fx.scaleByY,
    colorToHex = opt.colorToHex ?: fx.colorToHex,
    motionPath = opt.motionPath ?: fx.motionPath,
    autoRotatePath = opt.autoRotatePath ?: fx.autoRotatePath,
  )
}

@Composable
private fun SmallOptionPill(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(8.dp),
    color = if (selected) SlideOrange.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, if (selected) SlideOrange else MaterialTheme.colorScheme.outlineVariant),
  ) {
    Text(
      text = label,
      color = if (selected) SlideOrange else MaterialTheme.colorScheme.onSurface,
      fontSize = 11.sp,
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
    )
  }
}

@Composable
private fun CompactSecondsStepper(
  prefix: String,
  valueMs: Int,
  minMs: Int,
  maxMs: Int,
  stepMs: Int,
  onChange: (Int) -> Unit,
  tagPrefix: String,
) {
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
    ) {
      Text(prefix, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, end = 2.dp))
      Box(
        modifier = Modifier
          .size(24.dp)
          .clip(CircleShape)
          .clickable { onChange((valueMs - stepMs).coerceAtLeast(minMs)) }
          .testTag("${tagPrefix}_dec"),
        contentAlignment = Alignment.Center,
      ) {
        Icon(Icons.Rounded.Remove, contentDescription = "Giảm $prefix", modifier = Modifier.size(13.dp))
      }
      Text(
        text = String.format(Locale.US, "%.2fs", valueMs / 1000f),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(horizontal = 3.dp),
      )
      Box(
        modifier = Modifier
          .size(24.dp)
          .clip(CircleShape)
          .clickable { onChange((valueMs + stepMs).coerceAtMost(maxMs)) }
          .testTag("${tagPrefix}_inc"),
        contentAlignment = Alignment.Center,
      ) {
        Icon(Icons.Rounded.Add, contentDescription = "Tăng $prefix", modifier = Modifier.size(13.dp))
      }
    }
  }
}

/**
 * Full PC-style "Ngăn Hoạt họa (Animation Pane)" with:
 * - Play From Selected & Play All buttons
 * - Color-coded step badges, Effect + Object + Paragraph labels
 * - Proportional Mini Timeline Duration & Delay bar
 * - Effect Options & Timing Dialog trigger (⚙)
 * - Reorder Up/Down, Delete, quick Start/Duration/Delay controls
 * - Interactive Trigger groups (⚡ Kích hoạt khi nhấp) with edit, move to Main, and delete
 */
@Composable
fun PptxAnimationPane(
  slide: PptxSlidePage,
  isSidePanel: Boolean,
  selectedEffectIndex: Int = -1,
  onSelectEffectIndex: (Int) -> Unit = {},
  onUpdateTimeline: (PptxSlideTimeline) -> Unit,
  onSelectSpid: (String) -> Unit,
  onOpenEffectOptionsForMain: (mainIndex: Int) -> Unit = {},
  onOpenEffectOptionsForTrigger: (triggerSpid: String, stepIdx: Int, effIdx: Int) -> Unit = { _, _, _ -> },
  onPreviewFromIndex: (Int) -> Unit = {},
  onPreviewAll: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val flatEffects = remember(slide.timeline) { slide.timeline.flattenedMainEffects() }
  val triggers = slide.timeline.triggers
  val totalCount = flatEffects.size + triggers.sumOf { t -> t.steps.sumOf { it.effects.size } }
  val nameBySpid = remember(slide.elements) {
    slide.elements.associate { it.spid to PptxEffectsCatalog.objectDisplayName(it) }
  }

  // Max timeline span in ms for proportional mini timeline bar visualization
  val maxTimelineSpanMs = remember(flatEffects) {
    val maxEnd = flatEffects.maxOfOrNull { (it.delayMs + it.durMs).coerceAtLeast(250) } ?: 2000
    maxEnd.coerceAtLeast(2000).toFloat()
  }

  fun commitFlat(newFlat: List<PptxAnimEffect>) {
    onUpdateTimeline(
      PptxSlideTimeline.fromFlattenedMainEffects(
        flat = newFlat,
        existingTriggers = slide.timeline.triggers,
      )
    )
  }

  Surface(
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 2.dp,
    modifier = modifier
      .then(if (isSidePanel) Modifier.width(280.dp).fillMaxHeight() else Modifier.fillMaxWidth().heightIn(max = 240.dp))
      .testTag("pptx_animation_pane"),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      // Pane Header
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .background(MaterialTheme.colorScheme.surfaceContainer)
          .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = "Ngăn Hoạt họa ($totalCount)",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          color = SlideOrange,
          modifier = Modifier.weight(1f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (selectedEffectIndex in flatEffects.indices) {
          Surface(
            onClick = { onPreviewFromIndex(selectedEffectIndex) },
            shape = RoundedCornerShape(8.dp),
            color = Color(0xFF2563EB),
            modifier = Modifier.testTag("pptx_pane_play_from_btn"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              Icon(Icons.Rounded.PlayArrow, contentDescription = "Phát từ mục này", tint = Color.White, modifier = Modifier.size(13.dp))
              Text("Phát từ đây", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
        Surface(
          onClick = onPreviewAll,
          shape = RoundedCornerShape(8.dp),
          color = Color(0xFF16A34A),
          modifier = Modifier.testTag("pptx_pane_preview_btn"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = "Phát tất cả", tint = Color.White, modifier = Modifier.size(13.dp))
            Text("Phát tất cả", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
          }
        }
        IconButton(onClick = onClose, modifier = Modifier.size(30.dp).testTag("pptx_pane_close_btn")) {
          Icon(Icons.Rounded.Close, contentDescription = "Đóng ngăn hoạt họa", modifier = Modifier.size(16.dp))
        }
      }
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      if (totalCount == 0) {
        Box(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "Chưa có hoạt họa trên trang này.\nChạm đối tượng trên slide rồi chọn hiệu ứng ở thẻ Animations.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }
      } else {
        val stepNums = remember(flatEffects) {
          var n = 0
          flatEffects.map { fx ->
            if (fx.triggerType == "click" || n == 0) n += 1
            n
          }
        }
        LazyColumn(
          contentPadding = PaddingValues(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          itemsIndexed(flatEffects) { idx, fx ->
            val group = PptxEffectsCatalog.groupForEffect(fx)
            val badgeColor = Color(group.badgeHex)
            val objName = nameBySpid[fx.spid] ?: "Khối #${fx.spid}"
            val fxLabel = PptxEffectsCatalog.labelForEffect(fx)
            val paraTag = if (fx.paraStart != null) " · Đoạn ${fx.paraStart + 1}" else ""
            val isRowSelected = idx == selectedEffectIndex

            Surface(
              onClick = {
                onSelectEffectIndex(idx)
                onSelectSpid(fx.spid)
              },
              shape = RoundedCornerShape(10.dp),
              color = if (isRowSelected) SlideOrange.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceContainerLow,
              border = BorderStroke(if (isRowSelected) 1.5.dp else 1.dp, if (isRowSelected) SlideOrange else MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.fillMaxWidth().testTag("pptx_pane_row_$idx"),
            ) {
              Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Box(
                    modifier = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(badgeColor),
                    contentAlignment = Alignment.Center,
                  ) {
                    Text("${stepNums[idx]}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                  }

                  Column(modifier = Modifier.weight(1f)) {
                    Text(fxLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("$objName$paraTag", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }

                  // Effect Options & Timing gear
                  IconButton(
                    onClick = { onOpenEffectOptionsForMain(idx) },
                    modifier = Modifier.size(28.dp).testTag("pptx_pane_opts_$idx"),
                  ) {
                    Icon(Icons.Rounded.Tune, contentDescription = "Tùy chọn nâng cao", tint = SlideOrange, modifier = Modifier.size(16.dp))
                  }
                  IconButton(
                    onClick = {
                      if (idx > 0) {
                        val copy = flatEffects.toMutableList()
                        val item = copy.removeAt(idx)
                        copy.add(idx - 1, item)
                        commitFlat(copy)
                        onSelectEffectIndex(idx - 1)
                      }
                    },
                    enabled = idx > 0,
                    modifier = Modifier.size(26.dp),
                  ) {
                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Lên", modifier = Modifier.size(15.dp))
                  }
                  IconButton(
                    onClick = {
                      if (idx < flatEffects.lastIndex) {
                        val copy = flatEffects.toMutableList()
                        val item = copy.removeAt(idx)
                        copy.add(idx + 1, item)
                        commitFlat(copy)
                        onSelectEffectIndex(idx + 1)
                      }
                    },
                    enabled = idx < flatEffects.lastIndex,
                    modifier = Modifier.size(26.dp),
                  ) {
                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Xuống", modifier = Modifier.size(15.dp))
                  }
                  IconButton(
                    onClick = {
                      commitFlat(flatEffects.filterIndexed { i, _ -> i != idx })
                      onSelectEffectIndex(-1)
                    },
                    modifier = Modifier.size(26.dp),
                  ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Xóa hiệu ứng", tint = Color(0xFFDC2626), modifier = Modifier.size(16.dp))
                  }
                }

                // Mini PC Timeline Bar (delay offset + proportional duration bar)
                val delayFrac = (fx.delayMs / maxTimelineSpanMs).coerceIn(0f, 0.78f)
                val durFrac = (fx.durMs / maxTimelineSpanMs).coerceIn(0.08f, 1f - delayFrac)
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                ) {
                  Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                    if (delayFrac > 0.005f) {
                      Spacer(modifier = Modifier.weight(delayFrac))
                    }
                    Box(
                      modifier = Modifier
                        .weight(durFrac)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(badgeColor),
                    )
                    val rem = (1f - delayFrac - durFrac).coerceAtLeast(0f)
                    if (rem > 0.005f) {
                      Spacer(modifier = Modifier.weight(rem))
                    }
                  }
                }

                // Quick controls row
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  val (trigIcon, trigLabel) = when (fx.triggerType) {
                    "with" -> Icons.Rounded.Link to "Cùng trước"
                    "after" -> Icons.Rounded.Schedule to "Sau trước"
                    else -> Icons.Rounded.TouchApp to "Khi nhấp"
                  }
                  Surface(
                    onClick = {
                      val nextTrig = when (fx.triggerType) {
                        "click" -> "with"
                        "with" -> "after"
                        else -> "click"
                      }
                      commitFlat(flatEffects.mapIndexed { i, e -> if (i == idx) e.copy(triggerType = nextTrig) else e })
                    },
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                      Icon(trigIcon, contentDescription = trigLabel, modifier = Modifier.size(12.dp), tint = SlideOrange)
                      Text(trigLabel, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                  }

                  Text(
                    text = String.format(Locale.US, "T=%.2fs · Trễ=%.2fs", fx.durMs / 1000f, fx.delayMs / 1000f),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium,
                  )
                  if (fx.repeatCount != "1") {
                    Text(
                      text = "· Lặp:${fx.repeatCount}",
                      fontSize = 10.sp,
                      color = SlideOrange,
                      fontWeight = FontWeight.SemiBold,
                    )
                  }
                }
              }
            }
          }

          // Interactive Trigger Groups
          triggers.forEach { trig ->
            val trigObjName = nameBySpid[trig.triggerSpid] ?: "Khối #${trig.triggerSpid}"
            item(key = "trig_hdr_${trig.triggerSpid}") {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(6.dp))
                  .background(Color(0xFF7C3AED).copy(alpha = 0.12f))
                  .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                Icon(Icons.Rounded.Bolt, contentDescription = null, tint = Color(0xFF7C3AED), modifier = Modifier.size(14.dp))
                Text(
                  text = "Kích hoạt khi nhấp: $trigObjName",
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  color = Color(0xFF7C3AED),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
            trig.steps.forEachIndexed { sIdx, step ->
              step.effects.forEachIndexed { eIdx, fx ->
                item(key = "trig_${trig.triggerSpid}_${sIdx}_${eIdx}") {
                  val grpColor = Color(PptxEffectsCatalog.groupForEffect(fx).badgeHex)
                  val objName = nameBySpid[fx.spid] ?: "Khối #${fx.spid}"
                  Surface(
                    onClick = { onSelectSpid(fx.spid) },
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, Color(0xFF7C3AED).copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      Box(
                        modifier = Modifier.size(20.dp).clip(RoundedCornerShape(5.dp)).background(grpColor),
                        contentAlignment = Alignment.Center,
                      ) {
                        Text("⚡", fontSize = 10.sp, color = Color.White)
                      }
                      Column(modifier = Modifier.weight(1f)) {
                        Text(PptxEffectsCatalog.labelForEffect(fx), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(objName, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                      }
                      IconButton(
                        onClick = { onOpenEffectOptionsForTrigger(trig.triggerSpid, sIdx, eIdx) },
                        modifier = Modifier.size(28.dp),
                      ) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Tùy chọn", tint = SlideOrange, modifier = Modifier.size(15.dp))
                      }
                      IconButton(
                        onClick = {
                          onUpdateTimeline(
                            PptxSlideTimeline.moveTriggerEffectToMain(slide.timeline, trig.triggerSpid, sIdx, eIdx)
                          )
                        },
                        modifier = Modifier.size(28.dp),
                      ) {
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Đưa về trình tự chính", tint = Color(0xFF2563EB), modifier = Modifier.size(15.dp))
                      }
                      IconButton(
                        onClick = {
                          val newTrigs = slide.timeline.triggers.mapNotNull { seq ->
                            if (seq.triggerSpid != trig.triggerSpid) return@mapNotNull seq
                            val ns = seq.steps.mapIndexedNotNull { si, st ->
                              if (si != sIdx) return@mapIndexedNotNull st
                              val ke = st.effects.filterIndexed { ei, _ -> ei != eIdx }
                              if (ke.isEmpty()) null else st.copy(effects = ke)
                            }
                            if (ns.isEmpty()) null else seq.copy(steps = ns)
                          }
                          onUpdateTimeline(slide.timeline.copy(triggers = newTrigs))
                        },
                        modifier = Modifier.size(28.dp),
                      ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Xóa", tint = Color(0xFFDC2626), modifier = Modifier.size(15.dp))
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
