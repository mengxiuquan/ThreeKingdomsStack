package com.sgstack.game.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.sgstack.game.core.engine.GameWorld
import com.sgstack.game.core.engine.SaveRepository
import com.sgstack.game.core.model.*
import com.sgstack.game.render.stack.MapGLSurfaceView
import com.sgstack.game.ui.components.*
import com.sgstack.game.ui.theme.CivColors
import com.sgstack.game.ui.theme.CivGoldTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

private enum class ActiveModal {
    NONE, DISPATCH, CITY, RECRUIT, GENERALS, REPORTS
}

/**
 * 《三国堆叠志》主入口 Activity：
 * - 底层全屏铺满 OpenGL ES 2.0 高清写实精灵堆叠大地图
 * - 上层叠加 100% 全中文深靛青鎏金 Compose HUD
 * - 内置 20Hz 实时仿真步进与切后台自动 JSON 存档
 */
class MainActivity : ComponentActivity() {

    private lateinit var world: GameWorld
    private var glView: MapGLSurfaceView? = null
    private lateinit var saveFile: File

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableImmersiveFullscreen()

        saveFile = File(filesDir, "sgstack_save_v1.json")
        world = GameWorld()
        world.setHasSavedGame(saveFile.exists() && saveFile.length() > 16)

        // 20Hz 核心仿真驱动协程（行军、产出、AI 扩张与自动保存）
        lifecycleScope.launch(Dispatchers.Default) {
            var lastNanos = System.nanoTime()
            var autoSaveSec = 0.0
            while (isActive) {
                delay(50L)
                val now = System.nanoTime()
                val dt = ((now - lastNanos) / 1_000_000_000.0).coerceIn(0.0, 0.25)
                lastNanos = now
                world.tick(dt)
                if (world.uiState.value.started) {
                    autoSaveSec += dt
                    if (autoSaveSec >= 25.0) {
                        autoSaveSec = 0.0
                        persistWorldQuietly()
                    }
                }
            }
        }

        setContent {
            CivGoldTheme {
                GameRootScreen()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        glView?.onResume()
    }

    override fun onPause() {
        super.onPause()
        glView?.onPause()
        if (world.uiState.value.started) {
            persistWorldQuietly()
        }
    }

    private fun persistWorldQuietly() {
        runCatching {
            val encoded = SaveRepository.encode(world.exportSnapshot())
            saveFile.writeText(encoded)
        }
    }

    private fun loadWorldFromDisk(): Boolean {
        return runCatching {
            if (!saveFile.exists()) return false
            val snap = SaveRepository.decode(saveFile.readText()) ?: return false
            world.loadSnapshot(snap)
            glView?.setDemoOrbit(false)
            glView?.focusOnTile(snap.city.capitalPos)
            true
        }.getOrDefault(false)
    }

    private fun enableImmersiveFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    @Composable
    private fun GameRootScreen() {
        val state by world.uiState.collectAsState()
        var activeModal by remember { mutableStateOf(ActiveModal.NONE) }
        var dispatchAction by remember { mutableStateOf(MarchActionType.ATTACK) }
        var camX by remember { mutableFloatStateOf(24f) }
        var camY by remember { mutableFloatStateOf(24f) }
        var toastMsg by remember { mutableStateOf<String?>(null) }
        var lastRecruited by remember { mutableStateOf<GeneralTemplate?>(null) }
        var lastRecruitMsg by remember { mutableStateOf<String?>(null) }
        var dismissedVictory by remember { mutableStateOf(false) }

        fun notify(msg: String?) {
            if (!msg.isNullOrBlank()) toastMsg = msg
        }

        LaunchedEffect(toastMsg) {
            if (toastMsg != null) {
                delay(3200L)
                toastMsg = null
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            // 底层：OpenGL ES 2.0 高清写实精灵堆叠沙盘
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    MapGLSurfaceView(
                        context = ctx,
                        world = world,
                        onTileTapped = { pos ->
                            if (world.uiState.value.started) {
                                world.selectTile(pos)
                            }
                        },
                        onCameraChanged = { x, y, _ ->
                            camX = x
                            camY = y
                        }
                    ).also { view ->
                        glView = view
                        view.setDemoOrbit(!world.uiState.value.started)
                    }
                }
            )

            // 开局选阵营浮层
            if (!state.started) {
                TitleFactionOverlay(
                    hasSavedGame = state.hasSavedGame,
                    onContinueSave = {
                        if (!loadWorldFromDisk()) notify("读取存档失败，请重新开启霸业")
                    },
                    onStartFaction = { faction ->
                        world.startNewGame(faction)
                        glView?.setDemoOrbit(false)
                        glView?.focusOnTile(world.uiState.value.city.capitalPos)
                        persistWorldQuietly()
                    }
                )
            } else {
                // 顶部深靛青鎏金资源条
                TopResourceBar(
                    state = state,
                    cameraTileX = camX.toInt(),
                    cameraTileY = camY.toInt(),
                    onRotateClick = { glView?.rotateByDegrees(45f) },
                    onResetNorthClick = { glView?.resetNorth() },
                    onSaveClick = {
                        persistWorldQuietly()
                        notify("霸业进度已保存至本地！")
                    },
                    modifier = Modifier.align(Alignment.TopCenter)
                )

                // 顶部军情播报条
                val activeNotice = toastMsg ?: state.bannerMessage
                if (!activeNotice.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 56.dp)
                            .background(Color(0xD812202E), RoundedCornerShape(16.dp))
                            .border(1.dp, CivColors.BrassGold, RoundedCornerShape(16.dp))
                            .clickable {
                                toastMsg = null
                                world.clearBanner()
                            }
                            .padding(horizontal = 16.dp, vertical = 5.dp)
                    ) {
                        Text(activeNotice, color = CivColors.BrightGold, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                // 左下角：圆形黄铜天下大势小地图
                CircularMinimap(
                    state = state,
                    cameraX = camX,
                    cameraY = camY,
                    onJumpTo = { pos ->
                        glView?.focusOnTile(pos)
                        world.selectTile(pos)
                    },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 10.dp, bottom = 8.dp)
                )

                // 底部居中：写实主将立绘卡 + 行军队列 + 6键功能栏
                BottomCommandBar(
                    state = state,
                    onCycleShowcaseSquad = {
                        val next = (state.activeShowcaseSquadIndex + 1) % state.squads.size.coerceAtLeast(1)
                        world.selectShowcaseSquad(next)
                    },
                    onFocusPos = { pos -> glView?.focusOnTile(pos) },
                    onOpenDispatch = {
                        dispatchAction = MarchActionType.ATTACK
                        activeModal = ActiveModal.DISPATCH
                    },
                    onOpenRecruit = { activeModal = ActiveModal.RECRUIT },
                    onOpenCity = { activeModal = ActiveModal.CITY },
                    onOpenGenerals = { activeModal = ActiveModal.GENERALS },
                    onOpenSquads = { activeModal = ActiveModal.GENERALS },
                    onOpenReports = {
                        world.markReportsRead()
                        activeModal = ActiveModal.REPORTS
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp, end = 48.dp)
                )

                // 右下角：选中地块/城池详情卡
                val selTile = state.selectedTile
                if (selTile != null) {
                    TileDetailCard(
                        state = state,
                        tile = selTile,
                        isConnected = world.isConnectedToPlayer(selTile.pos),
                        onAttack = {
                            dispatchAction = MarchActionType.ATTACK
                            activeModal = ActiveModal.DISPATCH
                        },
                        onMove = {
                            dispatchAction = MarchActionType.MOVE
                            activeModal = ActiveModal.DISPATCH
                        },
                        onTuntian = {
                            dispatchAction = MarchActionType.FARM_TUNTIAN
                            activeModal = ActiveModal.DISPATCH
                        },
                        onBuildTower = {
                            notify(world.buildStructureOnTile(selTile.pos, FieldStructure.WATCHTOWER))
                        },
                        onAbandon = {
                            notify(world.abandonTile(selTile.pos))
                        },
                        onReturnHome = {
                            val firstSquad = state.squads.firstOrNull()
                            if (firstSquad != null) {
                                notify(world.dispatchSquad(firstSquad.id, state.city.capitalPos, MarchActionType.RETURN))
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 10.dp, bottom = 8.dp)
                    )
                }

                // 各类功能弹窗
                when (activeModal) {
                    ActiveModal.DISPATCH -> {
                        val target = state.selectedTile ?: world.tileAt(state.city.capitalPos)
                        DispatchModal(
                            state = state,
                            targetTile = target,
                            actionType = dispatchAction,
                            onConfirm = { squadId ->
                                val err = world.dispatchSquad(squadId, target.pos, dispatchAction)
                                if (err != null) notify(err) else {
                                    activeModal = ActiveModal.NONE
                                    persistWorldQuietly()
                                }
                            },
                            onDismiss = { activeModal = ActiveModal.NONE }
                        )
                    }
                    ActiveModal.CITY -> {
                        CityBuildModal(
                            state = state,
                            onUpgrade = { type -> notify(world.upgradeBuilding(type)); persistWorldQuietly() },
                            onConscript = { amt -> notify(world.conscriptReserve(amt)); persistWorldQuietly() },
                            onDismiss = { activeModal = ActiveModal.NONE }
                        )
                    }
                    ActiveModal.RECRUIT -> {
                        RecruitModal(
                            state = state,
                            lastRecruited = lastRecruited,
                            lastRecruitMsg = lastRecruitMsg,
                            onRecruit = {
                                val (tpl, msg) = world.recruitWithCopper()
                                if (tpl != null) lastRecruited = tpl
                                lastRecruitMsg = msg
                                persistWorldQuietly()
                            },
                            onDismiss = { activeModal = ActiveModal.NONE }
                        )
                    }
                    ActiveModal.GENERALS -> {
                        GeneralsAndSquadModal(
                            state = state,
                            onRefillTroops = { sid -> notify(world.refillSquadTroops(sid)); persistWorldQuietly() },
                            onChangeTroopType = { sid, t -> notify(world.changeSquadTroopType(sid, t)) },
                            onAssignGeneral = { sid, gid -> notify(world.assignGeneralToSquad(sid, gid)) },
                            onDismiss = { activeModal = ActiveModal.NONE }
                        )
                    }
                    ActiveModal.REPORTS -> {
                        BattleReportModal(
                            state = state,
                            onDismiss = { activeModal = ActiveModal.NONE }
                        )
                    }
                    ActiveModal.NONE -> Unit
                }

                // 攻克洛阳霸业达成弹窗
                if (state.victoryAchieved && !dismissedVictory) {
                    VictoryModal(
                        faction = state.playerFaction,
                        powerScore = state.powerScore,
                        onContinuePlaying = { dismissedVictory = true }
                    )
                }
            }
        }
    }
}
