# HyperModifier 1.7.2

## 修复与改进

- **修复新版小米服务框架（`com.xiaomi.xmsf`）超级岛焦点认证签名不兼容并实现跨版本自动适配**：
  - 修复在 `OS4.0.100.5` / `com.xiaomi.xmsf 70006012` 等版本中因 R8 内联 `AuthSession` 成功结果构造方法导致的 `NoSuchMethodException: Unsupported XMS Focus authentication signatures`。
  - 主路径改为锚定跨进程公开 AIDL 协议边界（`IAuthService` / `IAuthService$Stub` / `IAuthServiceCallback`），在运行时自动发现并挂接任意 `IAuthService` 服务端实现类的异步 `auth` 与同步 `syncAuth`，仅在开关启用时将认证失败结果改写为标准成功 `Bundle`，免疫后续 `AuthSession` 混淆、内联、重构及 Split APK 延迟加载。
  - 保留 `AuthSession` 内部探测作为历史/特化版本兜底，并补充 R8 内联场景下按唯一字段合成成功结果的回退路径；签名或字段存在歧义时仍拒绝安装并通过诊断记录上报。
