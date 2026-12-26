# 买什么（库存模拟器 / 极简适老家庭共享购物清单）

面向奶奶、爷爷及全家多成员的 **极致清爽、零干扰、Win8 纯白大方块「家庭共享购物清单」** 原生 Android 应用（Kotlin + XML，1.6 MB 极轻量，适配 4GB 内存老款安卓手机）。

## 核心特性

- **极简三方块首页（Win8 Metro 适老版）**
  - 顶部通栏超大白色主块：**`今日购物清单`**（简洁买菜模式下显示 **`今天要买`**）
  - 底部左右双白色方块：**`家庭多人同步`** | **`设置与身份`**
- **极致清爽「今日购物清单」**
  - 顶栏仅保留 **`| 今日购物清单`**，无任何多余提示与干扰按钮
  - 每行卡片只留 **`物品名  数量单位`**（如 `西红柿  2斤`、`抽纸  1提`）+ 右侧唯一绿色 **`买好了`** 按钮（点一下即移出清单并同步全家；点左侧文字仍可安静编辑数量/单位）
  - 底部固定栏：**`← 返回首页`** + **`＋ 记一个要买的`**（一屏免滑弹窗：名称 + 超大 `－ / ＋` 数量加减器 + 15 种常用单位）
- **多人家庭双通道实时同步（零后台常驻）**
  - **家里同 Wi-Fi 免服务器自动直连**：App 在前台时通过 UDP 发现 + 内嵌 HTTP 自动合并互传
  - **出门 4G/5G 轻量云端同步**：支持填入自带零依赖 [`sync-server/server.py`](sync-server/server.py) 或 [`sync-server/cloudflare_worker.js`](sync-server/cloudflare_worker.js) 地址，6 位家庭口令（默认 `863920`）全家不限人数共享

## 目录结构

- `买什么-v1.0.apk` — 已签名正式发布版安装包（Android 7.0 / API 24+，1.6 MB）
- `android-app/` — 原生 Android Kotlin/XML 源码与单元测试
- `sync-server/` — 可选多人家庭云端同步服务端（Python 零依赖版 / Cloudflare Worker 版）
- `design_spec.md` — 极简适老设计规格书
- `NOTES.md` — 开发进度、验证记录与校验信息
- `prototype/` — 早期交互原型页面

## 本地编译说明

```bash
cd android-app
# 1. 运行单元测试与 Debug 构建
gradle testDebugUnitTest assembleDebug

# 2. 若需签名 Release 包，在项目根目录创建 keystore/keystore.properties（已被 .gitignore 忽略）
#    包含 storeFile / storePassword / keyAlias / keyPassword，再执行：
gradle assembleRelease
```
