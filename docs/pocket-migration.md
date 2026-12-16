# ZZULIpocket → LightZ-core 全量迁移计划

**目标：所有可复用业务实现归 Core，不只是把网络请求封成 SDK。** 换一个客户端，给定同一份数据、偏好和时刻，应该得到相同的课程、冲突、成绩分组、统计与小组件内容。LightZ 只决定怎么展示、何时请求系统权限和如何响应用户操作。

本页是两仓共用的范围清单。逻辑项已有合成测试；校方在线来源仍待授权验证，不是服务可用性声明。

## 基线与取舍

固定 [ZZULIpocket 083df79](https://github.com/kelejichiya/ZZULIpocket/tree/083df794ae575cb14833c09a89346e69f2708d15)（2026-10-28），下表路径相对其 [主源码目录](https://github.com/kelejichiya/ZZULIpocket/tree/083df794ae575cb14833c09a89346e69f2708d15/app/src/main/java/com/zzupocket/app)。对照 [轻工大移植说明](https://github.com/kelejichiya/ZZULIpocket/blob/083df794ae575cb14833c09a89346e69f2708d15/docs/轻工大移植说明.md)、`ui/nav/AppNav.kt`、`ui/campus/CampusScreen.kt` 和清单注册项区分三种情况：

- **对齐**：轻大版本有对应用户场景，按可观察行为验收。第三方已有实现不等于 LightZ 已获接入许可。
- **提取**：上游有通用算法、部分页面或遗留实现。先完成离线能力与合成测试；独立核实轻大数据源后才能开入口。校园卡、电费在上游「更多」里仍标为待开发，研究生入口已隐藏，专注有模型与测试但没有独立导航页。
- **替代**：平台界面按 LightZ 设计重做；校方授权、密钥保护、网络和诊断按当前约束重设，不照搬旧校配置、个人数据、会话处理或探测工具。只实现等价的合法用户目标，不能支持的路径明确标记不可用。

上游采用 [MIT 许可](https://github.com/kelejichiya/ZZULIpocket/blob/083df794ae575cb14833c09a89346e69f2708d15/LICENSE)。首次移入源码、测试或实质性片段时，同一提交保留原版权与完整许可，登记上游提交、来源路径、目标文件、修改内容以及制品中的许可位置。资源和外部服务条款另核，不能用 README 致谢代替许可。此规划未复制上游实现。

## 代码放在哪里

| 交付单元 | 负责 | 禁止依赖 |
| --- | --- | --- |
| `:core/commonMain` | 公共门面、领域模型、服务适配、数据校验、同步与缓存策略、计算规则、可观察状态、平台端口 | Android SDK、Compose、LightZ 源码及平台数据库类型 |
| `:core/commonTest` | 合成夹具、可控时钟、内存存储与假数据源，回放同一组操作 | 真实学校账号、联网、真机 |
| `:core-android`（Core 仓，按需引入） | 实现存储、密钥保护、偏好、定时刷新及定位适配；可用 Room、DataStore、Keystore 与 WorkManager | LightZ、导航、Compose 界面、自动申请权限 |
| LightZ `:app` | Compose、ViewModel、系统授权页面与权限交互、图片选择与裁剪、桌面组件渲染及注册、系统跳转、关于与许可展示 | 上游代码、原始教务格式、私有数据库表和重复的业务判断 |

先建一个 KMP 模块，按下表划分包；到需要实际 Android 存储时再加平台制品，不为每项功能建 Gradle 模块。依赖方向为 `LightZ → core-android → core`，纯 KMP 消费者只引用 `core` 并注入端口。两个制品同版本发布，公共接口不出现 `Context`、`Flow<RoomEntity>` 或平台颜色类型。

## 功能逐项对齐

| ID · 阶段 | 上游定位与处理 | Core 交付和验收样例 |
| --- | --- | --- |
| P01 · 逻辑已测 | `core`、`core/school`、`core/net`、`core/crypto`、`data/auth`、`data/qingguo` 登录部分、`ui/login`、`ui/diag`、`ui/web` · 替代 | `access`：学校档案、服务目录、账号状态、输入校验、官方短信/扫码入口能力、取消/失效、退出与脱敏状态摘要。校外教务仅 WebVPN；只支持网页时不能宣称原生已连接。 |
| P02 · 逻辑已测 | `Enrollment`、`WeekSettings`、`ScheduleText`、`domain/ScheduleModels`、`WeekAlignment`、`data/qingguo` 课表、`data/repo/ScheduleRepository` · 对齐 | `schedule`：入学年与手动覆盖、学期范围、首周起点、周起始偏好、校区节次、单双周和周段、地点整理、周次压缩、课程总览与同格合并。手调首周后日历、周表和今天同步变化。 |
| P03 · 逻辑已测 / M1 | `domain/PlanModels`、`ui/schedule/PlanEditor`、`ScheduleViewModel` · 对齐 | `plans`：增删改、指定周次或单双周、地点和配色键；按相交周次、星期、节次检测冲突，编辑排除自身。刷新教务只替换官方层，不删除自定义日程。 |
| P04 · 逻辑已测 / M1 | `data/repo/TodayTimetable`、`ui/today/TodayTimeline`、`TodayViewModel`、`TodayModules` · 对齐 | `agenda`：最近结束、进行中、未开始、空档、自定义日程、下一节与跨日查找。上课含开始、不含结束；没有作息时不猜测正在上课。 |
| P05 · 逻辑已测 / M2 | `SyncPolicy`、`data/db`、`data/prefs`、`data/profile`、`data/repo`、`core/AppGraph` · 对齐 | `sync`、`storage`：重启恢复、按来源和学期隔离、有效期、并发合并、原子更新、错误与上次成功时间。过期保留快照；退出清除数据、任务及组件内容，旧请求不得写回。 |
| P06 · 逻辑已测 / M2 | `domain/ReportModels`、`data/qingguo/QingguoReportScraper`、`ui/grades` · 对齐 | `reports`：成绩同学期合并、正倒序、平时/期中/期末/综合分，保留非数字等级和缺项；考试时间、地点、座位及官网入口。明确暂无考试与获取失败不同。 |
| P07 · 逻辑已测 / M2 | `domain/StudentProfile`、`data/qingguo/QingguoProfileScraper`、`ui/profile` · 对齐 | `profile`：基本信息、学籍、院系与班级分组，证件和考生号默认遮蔽。敏感字段按需单项展示，复制需用户确认；持久化须单独同意、加密且可清除。 |
| P08 · 逻辑已测 / M2 | `data/qingguo/QingguoClassroomSource`、`ui/classroom`、`domain/RoomModels`、`data/repo/RoomRepository` · 对齐 | `classrooms`：东风、科学、禹州校区，教室类型、周次、星期、起止节校验，按楼分组、自然排序、占用相交计算和缓存时效。楼房过滤依数据源，过期不能标为实时空闲。 |
| P09 · 逻辑已测 / M3 | `data/home`、`ui/today/HomeOverview` · 对齐 | `overview`：三周与整月日期格、跨月、节假日/调休、下一节日、当前天气和高低温。定位可拒绝，优先手选或上次城市，再回退郑州；无官方调休数据不能推断停课。 |
| P10 · 逻辑已测 / M3 | `ui/widget/WidgetSchedule`、`WidgetData`、三个课表组件、`Widgets` · 对齐 | `widgets`：下一节、今日课程、今明课表三种摘要，剩余课程、容量裁剪、下次刷新时刻、点击目标与隐私状态。与 P04 共用时间判断，测试午夜、下课边界和无缓存。 |
| P11 · 逻辑已测 / M3 | `ui/schedule` 显示设置、`ui/settings`、`ui/theme`、`UiPrefsStore` · 对齐/替代 | `preferences`：周末显隐、课程字段、密度、边框、当前课标记、单色/多色、三套课色及亮度、背景透明度/模糊/遮罩、深浅色和主题偏好；校验范围与旧值迁移。壁纸处理与 Smartisan 风格由 App 实现。 |
| P12 · 逻辑已测 / M4 | `domain/CardModels`、`data/ecard`、`CardRepository`、`ui/campus/Card*`、`ui/today/TodayCardBalance` · 提取 | `card`：余额、分页与增量去重、时间范围筛选、收支/商户/每日统计。无流水不等于零支出。只读，不做支付。 |
| P13 · 逻辑已测 / M4 | `domain/EnergyStats`、`data/energy`、`ElectricityRepository`、`data/room`、`data/work`、`ui/campus`、`ui/energy`、`ui/widget/WidgetBalance` · 提取 | `energy`：房间目录与选择、照明/空调分表、采样计划、充值修正、缺日估算、日均/费用/剩余天数与低余额提示。仅使用获准数据，未绑定不启动后台任务；校验目录来源，不照搬旧校房间表。 |
| P14 · 逻辑已测 / M4 | `domain/FocusModels`、`FocusStats`、`FocusHeatmap`、`data/db/FocusEntities` · 提取 | `focus`：番茄钟、暂停恢复、长短休息轮次、记录、标签统计、连续天数、热力图和已完成专注时间轴。用可控时钟验证暂停期间不计时、跨日归属、重启恢复。 |
| P15 · 逻辑已测 / M4 | `domain/AcademicTrack`、`data/eas`、`data/gms`、`data/lib` · 提取/替代 | `capabilities`：保留不同学籍的学期映射、课表归一、教学周校准和图书馆官方入口能力。旧校适配器不注册为轻大数据源；不能凭请求失败推断研究生身份。 |
| P16 · 跨阶段 | `MainActivity`、`NieQingApp`、`ui/nav`、`ui/about`、`ui/components`、资源、Manifest 与预览工具 · 替代 | Core 输出服务可用性、相对时间所需状态、跳转意图、数据来源与许可信息。App 负责生命周期、路由、图表、文案和资源；组件点入目标只消费一次。调试页只展示安全摘要。 |

## 迁移顺序与接口

1. **M0 · 能力表**：按服务和访问路径分别记录 `Unverified / Unavailable / WebOnly / NeedsAuthorization / Ready`。先做 P01、P16 的最小骨架；某项服务能访问不能代表其他服务也可用。校内与校外验收见[课表契约](contract.md)。
2. **M1 · 第一个可消费版本**：P02–P04。拟定 `schedule.observeWeek(termId, week)`、`plans.conflicts(draft)`、`plans.save(draft)`、`agenda.at(instant)`。先用合成课表从周视图走到冲突编辑、下一节；不等真实接入，不在 App 写临时计算逻辑。
3. **M2 · 设备与教务**：P05 先行，再按 P06、P07、P08 分批交付。`observe…` 读本地状态，`refresh…` 显式刷新，失败不覆盖旧值。每项服务独立开关；尚未获准读取时仅提供有依据的网页路径。
4. **M3 · 桌面与个性化**：P09–P11。`widgets.snapshot(kind, capacity, instant)` 复用 `agenda`，由 App 提供可显示容量，Core 给出内容及刷新边界；个性化设置不能改变真实课程数据。
5. **M4 · 补齐遗留能力**：P12–P15 分别验收离线逻辑和在线来源。没有轻大来源时记录阻塞原因，不用旧校数据或空白入口冒充完成。完成 P16 的许可、状态与跳转核对。

## 防漏与完成标准

基线为 `app/src/main` 的 126 个 Kotlin 文件、`app/src/test` 的 32 个测试文件。不是要求复制同样数量的文件。迁移每个 ID 时登记上游文件、目标包、处理方式、测试名、验证结论和首个 SDK 版本；拆分跨层文件时标出迁到 Core 的函数和留给宿主的部分。升级基线前单独核对新增、删除和改名项。

| 上游测试组 | 数量 | 验收归属 |
| --- | ---: | --- |
| `core` | 6 | P01、P02、P05：输入、入学年、地点、周次、文本与刷新决策 |
| `data/qingguo`、`data/eas`、`data/gms` | 9 | P01、P02、P15：课表解析、映射、校准与脱敏；旧认证实现相关测试改为支持的授权结果与状态隔离契约 |
| `data/ecard`、`data/room` | 3 | P12、P13：余额、数据模型与目录 |
| `domain` | 8 | P02、P08、P12–P15：节次、教室、统计、计时、学籍和周对齐 |
| `ui/campus`、`ui/today`、`ui/widget` | 5 | P04、P10、P12、P13：将筛选、选择、时间轴、组件内容等纯逻辑测试迁至 `commonTest` |
| `ui/theme` | 1 | P11：偏好规则归 Core，动态配色与可读性由 LightZ 验收 |

每项分别记录 **逻辑已测 / 校方来源已验证或不适用 / 制品可消费 / App 已验收**。四项不可相互替代。新增合成回归：同一节课结束瞬间「今天」和组件一起切换；清缓存不误删日程，退出账号清除全部个人内容；无权限与未知数据不返回伪造的空列表。发布按 `core` → `core-android`（适用时）→ App 锁版本的顺序，禁止跨仓源文件依赖。
