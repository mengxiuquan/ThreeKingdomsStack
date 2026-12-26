# 《三国堆叠志》（ThreeKingdomsStack）

原生 Android（Kotlin + OpenGL ES 2.0 + Jetpack Compose）单机三国 SLG 手游，采用 **《文明 6》明快日光写实手绘风 · 高清平滑精灵堆叠（Sprite Stacking）沙盘引擎** 与 **100% 全中文深靛青鎏金 UI**。

## 核心特性
- **高清平滑写实精灵堆叠沙盘（OpenGL ES 2.0 + `GL_LINEAR`）**：单张 2048×2048 抗锯齿手绘切片图集，支持 360° 自由双指旋转、捏合缩放、日光层高光影与发光行军路线。
- **经典《三国志·战略版》SLG 循环**：48×48 三国大地图（许昌/成都/建业/虎牢关/赤壁要塞/剑阁/洛阳皇城）、A\* 绕水过桥寻路、连地铺路开荒、18 位三国名将与战法、骑/盾/弓/枪兵种克制、8 回合战报、主城城建征兵、铜币寻访招募、魏蜀吴自治 AI 扩张与本地 JSON 自动存档。
- **扩展写实立绘**：将写实武将头像按 ID 命名放入 `app/src/main/assets/portraits/<id>.jpg`（如 `guanyu.jpg`、`caocao.jpg`、`liubei.jpg` 等），重新编译即可自动展示。

## 构建与测试
```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```
APK 输出路径：`app/build/outputs/apk/debug/app-debug.apk`
