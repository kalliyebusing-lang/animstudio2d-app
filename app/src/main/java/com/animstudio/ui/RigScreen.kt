package com.animstudio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animstudio.engine.DrawingState
import com.animstudio.engine.ShapeStyle
import com.animstudio.engine.Tool
import com.animstudio.engine.ViewTransform
import com.animstudio.rig.AppMode
import com.animstudio.rig.PendingAction

private fun rigIcon(t: Tool): Ico = when (t) {
    Tool.BONE_CREATE -> Ico.BONE_ADD
    Tool.BONE_EDIT -> Ico.BONE
    Tool.BONE_POSE -> Ico.POSE
    Tool.MESH_MOVE -> Ico.GRID
    Tool.MESH_PAINT -> Ico.BRUSH
    Tool.PT_EDIT -> Ico.POINTS
    else -> Ico.CHAIN
}

@Composable
internal fun RigScreen(
    state: DrawingState,
    view: ViewTransform,
    tool: Tool,
    style: ShapeStyle,
    brushWidth: Float,
    sides: Int,
    notice: String,
    projectActions: List<Pair<String, () -> Unit>>,
    dark: Boolean,
    onTheme: () -> Unit,
    onMode: (AppMode) -> Unit,
    onRigTool: (Tool) -> Unit,
    onPanelTool: (Tool) -> Unit,
    onColor: (Color) -> Unit,
    onExportImage: () -> Unit,
    onImport: (Boolean) -> Unit,
    onRename: () -> Unit,
    onEditText: () -> Unit,
    onNewText: () -> Unit,
    onNotice: (String) -> Unit
) {
    var tab by remember { mutableStateOf(RigTab.OSSO) }
    var dockOpen by remember { mutableStateOf(true) }
    var posesOpen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme

    val sel = state.bones.firstOrNull { it.id == state.selectedBone }
    val chain = if (sel != null) state.ikChains.firstOrNull { it.tipId == sel.id } else null
    val parentName = if (sel != null) state.bones.firstOrNull { it.id == sel.parentId }?.name else null

    val message = when {
        state.recording != null ->
            "A gravar a ação " + (state.recording?.name ?: "") + ". Depois toca em Guardar ação (Smart)."
        state.rigPending == PendingAction.REPARENT -> "Toca no osso que será o novo pai."
        state.rigPending == PendingAction.AIM -> "Toca no osso para onde este osso vai olhar."
        state.rigPending == PendingAction.DRIVER -> "Toca no osso que vai comandar este."
        state.rigNotice.isNotEmpty() -> state.rigNotice
        else -> notice
    }

    Column(Modifier.fillMaxSize().background(colors.background)) {
        StudioTopBar(
            state = state,
            mode = AppMode.RIG,
            menuOpen = menuOpen,
            onMenu = { menuOpen = !menuOpen },
            onMode = onMode,
            onExport = {
                menuOpen = false
                onExportImage()
            }
        )

        Row(Modifier.fillMaxWidth().weight(1f)) {
            // Ferramentas do rig
            Column(
                Modifier.width(40.dp).fillMaxHeight().background(colors.surface).padding(vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                rigToolList.forEach { (t, _) ->
                    RailKey(rigIcon(t), tool == t, Modifier.weight(1f)) {
                        onRigTool(t)
                        // Durante a gravação de uma ação o separador Smart fica aberto.
                        if (state.recording == null) {
                            tab = when (t) {
                                Tool.BONE_POSE -> RigTab.POSE
                                Tool.MESH_MOVE, Tool.MESH_PAINT -> RigTab.MALHA
                                Tool.PT_EDIT -> RigTab.PONTOS
                                Tool.BONE_CHAIN -> RigTab.CADEIA
                                else -> RigTab.OSSO
                            }
                            posesOpen = false
                        }
                    }
                }
            }

            Box(Modifier.weight(1f).fillMaxHeight()) {
                DrawingCanvas(
                    state = state,
                    view = view,
                    tool = tool,
                    style = style,
                    brushWidth = brushWidth,
                    sides = sides,
                    onPick = onColor,
                    onNotice = onNotice,
                    modifier = Modifier.fillMaxSize().clipToBounds()
                )
                Text(
                    rigToolList.firstOrNull { it.first == tool }?.second ?: "",
                    fontSize = 11.sp,
                    color = colors.onSurface,
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                        .clip(RoundedCornerShape(5.dp)).background(colors.surface)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
                if (message.isNotEmpty()) {
                    Row(
                        Modifier.align(Alignment.BottomCenter).padding(6.dp)
                            .clip(RoundedCornerShape(6.dp)).background(colors.surfaceContainerHigh)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            message,
                            fontSize = 11.sp,
                            color = colors.onSurface,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (state.rigPending != PendingAction.NONE) {
                            Chip("Cancelar") { state.rigPending = PendingAction.NONE }
                        }
                    }
                }
                if (!dockOpen) {
                    Box(
                        Modifier.align(Alignment.CenterEnd)
                            .clip(RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp))
                            .background(colors.surfaceContainerHigh)
                            .clickable { dockOpen = true }
                            .padding(horizontal = 10.dp, vertical = 16.dp)
                    ) { Text("‹", fontSize = 18.sp, color = colors.onSurface) }
                }
                if (menuOpen) {
                    Submenu("Menu", { menuOpen = false }) {
                        Grid(projectActions.map { (label, action) ->
                            label to {
                                menuOpen = false
                                action()
                            }
                        })
                        Grid(
                            listOf(
                                "Repor vista" to { view.reset() },
                                (if (dark) "Tema claro" else "Tema escuro") to onTheme
                            )
                        )
                    }
                }
            }

            // Painel do lado direito
            if (dockOpen && !posesOpen && tab == RigTab.CAMADAS) {
                // O mesmo painel de camadas do modo Desenhar, com a ligação ao osso.
                LayerDock(state, { dockOpen = false }, onRename, onEditText, onNotice, width = 210.dp) {
                    LayerBinding(state)
                    Section("Acrescentar") {
                        Tiles(
                            TileItem("Imagem", Ico.IMAGE) { onImport(false) },
                            TileItem("Referência", Ico.REFERENCE) { onImport(true) },
                            TileItem("Texto", Ico.TEXT) { onNewText() }
                        )
                    }
                }
            } else if (dockOpen) {
                Column(Modifier.width(210.dp).fillMaxHeight().background(colors.surface)) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        val title = when {
                            posesOpen -> "Poses"
                            sel == null -> rigTabLabel(tab)
                            else -> sel.name +
                                (if (parentName != null) " (filho de " + parentName + ")" else " (raiz)") +
                                (if (chain != null) (if (chain.pinned) " · Pin" else " · IK") else "")
                        }
                        Text(
                            title,
                            fontSize = 12.sp,
                            color = colors.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (sel != null && !posesOpen) {
                            Box(
                                Modifier.clickable {
                                    state.updateBone(sel.id) { it.copy(visible = !it.visible) }
                                }.padding(3.dp)
                            ) { Glyph(Ico.EYE, if (sel.visible) colors.onSurface else colors.outlineVariant) }
                            Box(
                                Modifier.clickable {
                                    state.updateBone(sel.id) { it.copy(locked = !it.locked) }
                                }.padding(3.dp)
                            ) { Glyph(Ico.LOCK, if (sel.locked) colors.error else colors.outlineVariant) }
                        }
                        Chip("›") { dockOpen = false }
                    }
                    CompositionLocalProvider(LocalDock provides true) {
                        Box(Modifier.fillMaxWidth().weight(1f)) {
                            if (posesOpen) {
                                PosePanel(state)
                            } else {
                                RigPanel(state, tab, onPanelTool)
                            }
                        }
                    }
                }
            }
        }

        // Separadores
        Row(
            Modifier.fillMaxWidth().height(52.dp).background(colors.surface).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                Modifier.widthIn(max = 200.dp).horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LayerChips(
                    state,
                    dockOpen && !posesOpen && tab == RigTab.CAMADAS,
                    {
                        if (dockOpen && !posesOpen && tab == RigTab.CAMADAS) {
                            dockOpen = false
                        } else {
                            tab = RigTab.CAMADAS
                            posesOpen = false
                            dockOpen = true
                        }
                    },
                    onNotice
                )
            }
            Box(Modifier.width(1.dp).height(30.dp).background(colors.outlineVariant))
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RigTab.entries.filter { it != RigTab.CAMADAS }.forEach { t ->
                    Chip(rigTabLabel(t), selected = !posesOpen && tab == t) {
                        tab = t
                        posesOpen = false
                        dockOpen = true
                    }
                }
            }
            Shortcut(Ico.POSE, "Poses") {
                posesOpen = !posesOpen
                if (posesOpen) dockOpen = true
            }
        }
    }
}
