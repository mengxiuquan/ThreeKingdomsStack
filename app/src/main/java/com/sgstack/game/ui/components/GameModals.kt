package com.sgstack.game.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sgstack.game.core.engine.EconomyManager
import com.sgstack.game.core.engine.GameUiState
import com.sgstack.game.core.model.*
import com.sgstack.game.ui.theme.*

/**
 * 开局选阵营 / 继续存档浮层（背景为实时 360° 旋转的《文明 6》日光写实洛阳皇城精灵堆叠沙盘）。
 */
@Composable
fun TitleFactionOverlay(
    hasSavedGame: Boolean,
    onContinueSave: () -> Unit,
    onStartFaction: (Faction) -> Unit
) {
    var chosen by remember { mutableStateOf(Faction.WU) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0x990C1520), Color(0x660C1520), Color(0xCC0A131C))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        IndigoPanel(
            modifier = Modifier.width(640.dp).padding(16.dp),
            cornerRadius = 12.dp
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "三 国 堆 叠 志",
                    color = CivColors.BrightGold,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Serif
                )
                Text(
                    text = "高清写实精灵堆叠沙盘 · 经典连地开荒 · 魏蜀吴逐鹿洛阳",
                    color = CivColors.MutedSlate,
                    fontSize = 12.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Faction.playableFactions.forEach { faction ->
                        val selected = chosen == faction
                        val fCol = factionColor(faction)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (selected) fCol.copy(alpha = 0.28f) else Color(0x66101B26)
                                )
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) CivColors.BrightGold else CivColors.BrassGoldSoft,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { chosen = faction }
                                .padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = "${faction.displayName} · ${faction.rulerName}",
                                color = CivColors.IvoryText,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Serif
                            )
                            Text(
                                text = "起兵主城：${faction.capitalName}",
                                color = CivColors.BrightGold,
                                fontSize = 11.sp
                            )
                            Text(
                                text = faction.motto,
                                color = CivColors.MutedSlate,
                                fontSize = 10.sp,
                                lineHeight = 14.sp
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (hasSavedGame) {
                        SteelActionButton(
                            text = "继续上次霸业",
                            onClick = onContinueSave,
                            modifier = Modifier.width(170.dp),
                            fontSize = 14.sp
                        )
                    }
                    GoldActionButton(
                        text = "以【${chosen.displayName}】起兵天下",
                        onClick = { onStartFaction(chosen) },
                        modifier = Modifier.width(220.dp),
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun ModalBackdrop(
    title: String,
    subtitle: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB8081018))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        IndigoPanel(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .fillMaxHeight(0.86f)
                .clickable(enabled = false) {},
            cornerRadius = 10.dp
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = title,
                            color = CivColors.BrightGold,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Serif
                        )
                        Text(subtitle, color = CivColors.MutedSlate, fontSize = 11.sp)
                    }
                    SteelActionButton("关闭", onDismiss, fontSize = 11.sp)
                }
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = CivColors.BrassGoldSoft)
                Spacer(Modifier.height(10.dp))
                content()
            }
        }
    }
}

/**
 * 出征选队弹窗：展示每支部队兵力、士气、兵种克制提示与一键发兵。
 */
@Composable
fun DispatchModal(
    state: GameUiState,
    targetTile: MapTile,
    actionType: MarchActionType,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBackdrop(
        title = "${actionType.displayName} · ${targetTile.displayTitle}",
        subtitle = "坐标 (${targetTile.x},${targetTile.y}) · 守军 ${targetTile.garrisonTroops}（${targetTile.garrisonTroopType.displayName}）",
        onDismiss = onDismiss
    ) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.squads) { squad ->
                val troops = squad.generalIds.sumOf { state.generals[it]?.troops ?: 0 }
                val dist = squad.pos.manhattanTo(targetTile.pos)
                val rel = squad.troopType.counterRelationAgainst(targetTile.garrisonTroopType)
                val relText = when (rel) {
                    1 -> "兵种克制 +15%"
                    -1 -> "被守军克制 -15%"
                    else -> "兵种均势"
                }
                val relColor = when (rel) {
                    1 -> CivColors.JadeGreen
                    -1 -> CivColors.CrimsonLight
                    else -> CivColors.MutedSlate
                }
                val canGo = squad.status != SquadStatus.MARCHING && squad.status != SquadStatus.RETURNING && troops > 0

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0x88112030))
                        .border(1.dp, CivColors.BrassGoldSoft, RoundedCornerShape(6.dp))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(squad.name, color = CivColors.IvoryText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("【${squad.troopType.displayName}】", color = CivColors.BrightGold, fontSize = 12.sp)
                            Text(relText, color = relColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        val names = squad.generalIds.joinToString(" / ") { GeneralCatalog.get(it).name }
                        Text(
                            text = "武将：$names · 总兵力 $troops · 士气 ${squad.morale} · 距目标 $dist 格 · 状态：${squad.status.displayName}",
                            color = CivColors.MutedSlate,
                            fontSize = 11.sp
                        )
                    }
                    GoldActionButton(
                        text = if (canGo) "立即发兵" else "不可调遣",
                        onClick = { onConfirm(squad.id) },
                        enabled = canGo,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

/**
 * 主城城建与一键征兵弹窗。
 */
@Composable
fun CityBuildModal(
    state: GameUiState,
    onUpgrade: (BuildingType) -> Unit,
    onConscript: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBackdrop(
        title = "${state.playerFaction.capitalName}主城 · 城建与征兵",
        subtitle = "君王殿 Lv.${state.city.levelOf(BuildingType.PALACE)} · 预备兵 ${state.city.reserveTroops} · 单将带兵上限 ${state.city.maxTroopsPerGeneral()}",
        onDismiss = onDismiss
    ) {
        // 顶部快捷征兵条
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0x99162B3D))
                .border(1.dp, CivColors.BrassGold, RoundedCornerShape(6.dp))
                .padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("军营征兵处（当前预备兵：${state.city.reserveTroops}）", color = CivColors.BrightGold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                val cost1k = EconomyManager.conscriptCost(1000, state.city)
                Text("每征 1,000 兵消耗：粮 ${cost1k.food} / 木 ${cost1k.wood} / 铁 ${cost1k.iron} / 铜 ${cost1k.copper}", color = CivColors.MutedSlate, fontSize = 10.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SteelActionButton("征兵 +500", { onConscript(500) }, fontSize = 11.sp)
                GoldActionButton("征兵 +1500", { onConscript(1500) }, fontSize = 11.sp)
                GoldActionButton("征兵 +3000", { onConscript(3000) }, fontSize = 11.sp)
            }
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            items(BuildingType.entries) { bType ->
                val lv = state.city.levelOf(bType)
                val cost = state.city.upgradeCost(bType)
                val canAfford = state.resources.canAfford(cost) && lv < bType.maxLevel

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0x88101E2C))
                        .border(1.dp, CivColors.BrassGoldSoft, RoundedCornerShape(6.dp))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(bType.displayName, color = CivColors.IvoryText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("Lv.$lv / ${bType.maxLevel}", color = CivColors.BrightGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(bType.effectDesc, color = CivColors.MutedSlate, fontSize = 10.sp)
                        Text(
                            text = "升级所需：粮 ${cost.food} · 木 ${cost.wood} · 铁 ${cost.iron} · 石 ${cost.stone} · 铜 ${cost.copper}",
                            color = if (canAfford) CivColors.JadeGreen else CivColors.CrimsonLight,
                            fontSize = 10.sp
                        )
                    }
                    GoldActionButton(
                        text = if (lv >= bType.maxLevel) "已满级" else "立即升级",
                        onClick = { onUpgrade(bType) },
                        enabled = canAfford,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

/**
 * 铜币名将招募弹窗（纯单机无氪金，纯靠税收与攻城铜币招募 18 位三国名将）。
 */
@Composable
fun RecruitModal(
    state: GameUiState,
    lastRecruited: GeneralTemplate?,
    lastRecruitMsg: String?,
    onRecruit: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBackdrop(
        title = "名将寻访 · 招贤纳士",
        subtitle = "已收服名将 ${state.generals.size} / ${GeneralCatalog.all.size} · 当前铜币 ${state.resources.copper}",
        onDismiss = onDismiss
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 左侧：寻访台
            Column(
                modifier = Modifier
                    .weight(0.42f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0x99111E2D))
                    .border(1.dp, CivColors.BrassGold, RoundedCornerShape(8.dp))
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text("单机良心招募 · 铜币直抽", color = CivColors.BrightGold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                if (lastRecruited != null) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        GeneralPortraitView(
                            general = lastRecruited,
                            modifier = Modifier
                                .size(96.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(2.dp, CivColors.BrightGold, RoundedCornerShape(8.dp))
                        )
                        Text(
                            "${lastRecruited.faction.displayName} · ${lastRecruited.name}",
                            color = CivColors.IvoryText,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Serif
                        )
                        Text("自带战法：【${lastRecruited.tactic.name}】", color = CivColors.BrightGold, fontSize = 11.sp)
                    }
                } else {
                    Text(
                        "广发招贤榜，收服周瑜、关羽、诸葛亮、曹操、吕蒙等 18 位三国名将！",
                        color = CivColors.MutedSlate,
                        fontSize = 12.sp
                    )
                }
                if (!lastRecruitMsg.isNullOrBlank()) {
                    Text(lastRecruitMsg, color = CivColors.JadeGreen, fontSize = 11.sp)
                }
                GoldActionButton(
                    text = "铜币寻访一次（3,000 铜币）",
                    onClick = onRecruit,
                    enabled = state.resources.copper >= 3000L,
                    modifier = Modifier.fillMaxWidth(),
                    fontSize = 13.sp
                )
            }

            // 右侧：18 位名将图鉴一览
            LazyColumn(
                modifier = Modifier.weight(0.58f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(GeneralCatalog.all) { tpl ->
                    val owned = state.generals[tpl.id]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (owned != null) Color(0x88172C3D) else Color(0x550C1520))
                            .border(1.dp, if (owned != null) CivColors.BrassGold else Color(0x44506070), RoundedCornerShape(6.dp))
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GeneralPortraitView(
                            general = tpl,
                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(6.dp))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(tpl.name, color = CivColors.IvoryText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text(tpl.faction.displayName, color = factionColor(tpl.faction), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text("武${tpl.force} 智${tpl.intel} 统${tpl.command} 速${tpl.speed}", color = CivColors.MutedSlate, fontSize = 10.sp)
                            }
                            Text("【${tpl.tactic.name}】${tpl.tactic.description}", color = CivColors.MutedSlate, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(
                            text = if (owned != null) "已拥有 Lv.${owned.level}" else "未招募",
                            color = if (owned != null) CivColors.JadeGreen else CivColors.MutedSlate,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

/**
 * 中军大帐：武将编队、兵种切换与一键补兵弹窗。
 */
@Composable
fun GeneralsAndSquadModal(
    state: GameUiState,
    onRefillTroops: (String) -> Unit,
    onChangeTroopType: (String, TroopType) -> Unit,
    onAssignGeneral: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedSquadIdx by remember { mutableIntStateOf(0) }
    val squad = state.squads.getOrNull(selectedSquadIdx) ?: state.squads.firstOrNull()

    ModalBackdrop(
        title = "中军大帐 · 编队与兵种",
        subtitle = "预备兵 ${state.city.reserveTroops} · 部队统御上限 ${state.city.maxCommandCost()} · 骑→盾→弓→枪→骑",
        onDismiss = onDismiss
    ) {
        if (squad == null) return@ModalBackdrop

        // 顶部编队切换 + 一键补兵
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.squads.forEachIndexed { idx, sq ->
                    SteelActionButton(
                        text = sq.name,
                        onClick = { selectedSquadIdx = idx },
                        highlighted = idx == selectedSquadIdx,
                        fontSize = 12.sp
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                TroopType.entries.forEach { t ->
                    SteelActionButton(
                        text = t.displayName,
                        onClick = { onChangeTroopType(squad.id, t) },
                        highlighted = squad.troopType == t,
                        fontSize = 11.sp
                    )
                }
                GoldActionButton("一键补兵", { onRefillTroops(squad.id) }, fontSize = 12.sp)
            }
        }

        Spacer(Modifier.height(10.dp))

        // 当前编队 3 位武将槽位
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            for (slot in 0 until 3) {
                val gid = squad.generalIds.getOrNull(slot)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0x99122130))
                        .border(1.dp, if (slot == 0) CivColors.BrightGold else CivColors.BrassGoldSoft, RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    if (gid != null) {
                        val tpl = GeneralCatalog.get(gid)
                        val inst = state.generals[gid]!!
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GeneralPortraitView(
                                    general = tpl,
                                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(6.dp)).border(1.dp, CivColors.BrassGold, RoundedCornerShape(6.dp))
                                )
                                Column {
                                    Text(
                                        text = "${if (slot == 0) "主将·" else "副将·"}${tpl.name}",
                                        color = CivColors.IvoryText,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Lv.${inst.level} · 适性 ${tpl.aptitudeFor(squad.troopType).label} · 统御 ${tpl.cost}",
                                        color = CivColors.BrightGold,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                            Text("战法：【${tpl.tactic.name}】", color = CivColors.JadeGreen, fontSize = 10.sp)
                            Text("兵力：${inst.troops} / ${inst.maxTroops}（轻伤 ${inst.wounded}）", color = CivColors.IvoryText, fontSize = 10.sp)
                        }
                    } else {
                        Text(
                            text = "空副将位\n（点击下方已拥有武将上阵）",
                            color = CivColors.MutedSlate,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Text("已拥有武将池（点击加入当前编队）：", color = CivColors.BrightGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(state.generals.values.toList()) { inst ->
                val tpl = GeneralCatalog.get(inst.templateId)
                val inThis = inst.templateId in squad.generalIds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0x77101C28))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${tpl.faction.displayName}·${tpl.name} Lv.${inst.level}  [骑${tpl.cavalryApt.label} 盾${tpl.shieldApt.label} 弓${tpl.archerApt.label} 枪${tpl.spearApt.label}]  兵力 ${inst.troops}/${inst.maxTroops}",
                        color = CivColors.IvoryText,
                        fontSize = 11.sp
                    )
                    SteelActionButton(
                        text = if (inThis) "已在阵中" else "编入本队",
                        onClick = { onAssignGeneral(squad.id, inst.templateId) },
                        enabled = !inThis && squad.generalIds.size < 3,
                        fontSize = 10.sp
                    )
                }
            }
        }
    }
}

/**
 * 经典八回合战报典籍弹窗。
 */
@Composable
fun BattleReportModal(
    state: GameUiState,
    onDismiss: () -> Unit
) {
    var selectedReportId by remember(state.reports) { mutableStateOf(state.reports.firstOrNull()?.id) }
    val active = state.reports.firstOrNull { it.id == selectedReportId } ?: state.reports.firstOrNull()

    ModalBackdrop(
        title = "八回合战报典籍",
        subtitle = "共收录 ${state.reports.size} 份战报",
        onDismiss = onDismiss
    ) {
        if (active == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("暂无战报。点击大地图相邻地块发起【攻打】，交战后将自动收录详细 8 回合战报！", color = CivColors.MutedSlate, fontSize = 13.sp)
            }
            return@ModalBackdrop
        }

        Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // 左侧战报列表
            LazyColumn(modifier = Modifier.weight(0.36f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(state.reports) { rpt ->
                    val isSel = rpt.id == active.id
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isSel) Color(0xAA21374D) else Color(0x77101C28))
                            .border(1.dp, if (isSel) CivColors.BrightGold else CivColors.BrassGoldSoft, RoundedCornerShape(6.dp))
                            .clickable { selectedReportId = rpt.id }
                            .padding(9.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(rpt.locationName, color = CivColors.IvoryText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (rpt.attackerWon) "大胜" else "战败",
                                color = if (rpt.attackerWon) CivColors.BrightGold else CivColors.CrimsonLight,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text("${rpt.attackerName} VS ${rpt.defenderName}", color = CivColors.MutedSlate, fontSize = 10.sp)
                    }
                }
            }

            // 右侧战报详情流
            Column(
                modifier = Modifier
                    .weight(0.64f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0x990F1B28))
                    .border(1.dp, CivColors.BrassGoldSoft, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("${active.locationName}（${active.pos.x},${active.pos.y}）· ${active.turnsFought} 回合", color = CivColors.MutedSlate, fontSize = 11.sp)
                        Text("${active.attackerName} VS ${active.defenderName}", color = CivColors.IvoryText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = if (active.attackerWon) "大 胜" else "惜 败",
                        color = if (active.attackerWon) CivColors.BrightGold else CivColors.CrimsonLight,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Serif
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "我军：${active.attackerStartTroops} → ${active.attackerEndTroops}（回城恢复轻伤 ${active.attackerWoundedRecovered}）   |   敌军：${active.defenderStartTroops} → ${active.defenderEndTroops}",
                    color = CivColors.JadeGreen,
                    fontSize = 11.sp
                )
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = CivColors.BrassGoldSoft)
                Spacer(Modifier.height(8.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    items(active.logs) { entry ->
                        val prefix = if (entry.turn == 0) "[准备]" else "[第${entry.turn}回合]"
                        Text(
                            text = "$prefix ${entry.text}",
                            color = if (entry.isHighlight) CivColors.BrightGold else CivColors.IvoryText,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun VictoryModal(
    faction: Faction,
    powerScore: Int,
    onContinuePlaying: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize().background(Color(0xCC09111A)),
        contentAlignment = Alignment.Center
    ) {
        IndigoPanel(modifier = Modifier.width(440.dp), cornerRadius = 12.dp) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("天 下 归 一", color = CivColors.BrightGold, fontSize = 28.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Serif)
                Text(
                    text = "恭贺主公率领【${faction.displayName}】攻克司隶洛阳皇城，终结汉末乱世！最终霸业战力：$powerScore",
                    color = CivColors.IvoryText,
                    fontSize = 13.sp,
                    lineHeight = 20.sp
                )
                GoldActionButton("继续纵横沙盘", onContinuePlaying, modifier = Modifier.width(180.dp), fontSize = 14.sp)
            }
        }
    }
}
