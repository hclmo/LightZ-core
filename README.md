# LightZ-core

[郑在轻工（LightZ）](https://github.com/hclmo/LightZ) 使用的独立 Kotlin Multiplatform SDK，面向郑州轻工业大学的校园服务。非学校官方项目。

**当前阶段：离线业务与教务协议已落地，校方在线接入待授权验证。** 课表、日程、成绩分组、专注、校园卡统计和小组件摘要可在 JVM 上用合成数据验收。青果登录参数、课表解析、KYS 扫码和 WebVPN 票据复用已进入 `core`；OkHttp 适配在 `core-android`。尚未发布制品，也未用真实账号验证校方服务。

- [ZZULIpocket 迁移清单、分期与验收](docs/pocket-migration.md)
- [接入边界、课表契约与发布计划](docs/contract.md)
- [Agent 协作与隐私要求](AGENTS.md)
- [校方 WebVPN 使用说明](https://ic.zzuli.edu.cn/2022/0104/c14804a335191/page.htm)：校外教务访问须经[官方 WebVPN](https://webvpn.zzuli.edu.cn/)。

## 致谢

- [kelejichiya/ZZULIpocket](https://github.com/kelejichiya/ZZULIpocket)：全量业务迁移的源码与测试基线，采用 [MIT 许可](https://github.com/kelejichiya/ZZULIpocket/blob/083df794ae575cb14833c09a89346e69f2708d15/LICENSE)。
- [ShiYioo/zzuli-caslogin-sdk](https://github.com/ShiYioo/zzuli-caslogin-sdk)：统一身份认证、单点登录与 Kotlin API 设计参考。
- [zeife4/zzuli-grade-monitor](https://github.com/zeife4/zzuli-grade-monitor)：校外 WebVPN 和成绩更新场景参考。

已移入的青果加密与课表解析保留 [ZZULIpocket MIT 许可](THIRD_PARTY_LICENSES/ZZULIpocket-MIT.txt)。其他参考项目及资源单独核对授权。
