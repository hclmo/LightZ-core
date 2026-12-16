# LightZ-core

[郑在轻工（LightZ）](https://github.com/hclmo/LightZ) 使用的独立 Kotlin Multiplatform SDK，面向郑州轻工业大学的校园服务。非学校官方项目。

**当前阶段：全量迁移规划。** 目标是承接 ZZULIpocket 的全部可复用业务实现，包括原先写在页面和小组件中的计算。先交付可离线运行的课表与日程，再按服务验证校方接入。尚未发布制品，未验证校方是否提供适用于原生客户端的授权与数据接口。

- [ZZULIpocket 迁移清单、分期与验收](docs/pocket-migration.md)
- [接入边界、课表契约与发布计划](docs/contract.md)
- [Agent 协作与隐私要求](AGENTS.md)
- [校方 WebVPN 使用说明](https://ic.zzuli.edu.cn/2022/0104/c14804a335191/page.htm)：校外教务访问须经[官方 WebVPN](https://webvpn.zzuli.edu.cn/)。

## 致谢

- [kelejichiya/ZZULIpocket](https://github.com/kelejichiya/ZZULIpocket)：全量业务迁移的源码与测试基线，采用 [MIT 许可](https://github.com/kelejichiya/ZZULIpocket/blob/083df794ae575cb14833c09a89346e69f2708d15/LICENSE)。
- [ShiYioo/zzuli-caslogin-sdk](https://github.com/ShiYioo/zzuli-caslogin-sdk)：统一身份认证、单点登录与 Kotlin API 设计参考。
- [zeife4/zzuli-grade-monitor](https://github.com/zeife4/zzuli-grade-monitor)：校外 WebVPN 和成绩更新场景参考。

目前只完成规划，未移入上游代码。迁入时保留适用的版权和许可声明；其他参考项目及资源单独核对授权。
