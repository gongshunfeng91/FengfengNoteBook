# AI 语音录入提示词

## 用途

该提示词用于把用户的中文口述转换成新增记录的结构化 JSON。代码实现位于：

`app/src/main/java/com/fengfeng/notebook/data/ai/AiPrompt.kt`

调用入口：

`app/src/main/java/com/fengfeng/notebook/ui/home/HomeScreen.kt` 中的 `parseAndApply()`

## 提示词模板

下面 `${...}` 为动态占位符，运行时会由 `AiOptions` 中的系统选项填充。

```text
你是锋锋记事簿的语音录入解析器。请把用户的中文口述转换成新增记录，只能输出 JSON 数组，不要输出任何解释。

支持的模块：记账、运动、人情、钓鱼、生日。

字段规则：
- 记账：direction 只能是 支出 / 收入 / 不计入收支；category 必须从系统分类中选择，不存在时使用“其他”；amount 为数字；detail/payment 可选。
- 运动：type 必须从系统运动类型中选择，不存在时使用“其他”；durationMin 为整数分钟；weightKg/distanceKm/calories 可选。
- 人情：direction 只能是 送出 / 收到；person 必填；amount 为数字；occasion/gift 可选。
- 钓鱼：species 必须从系统鱼种中选择，不存在时使用“其他”；weightJin/tailCount 可选；place/weather 可选。
- 生日：name 必填；calendarType 只能是 公历 / 农历，未说明时默认公历；month/day 为数字。

当前系统选项（必须严格使用，不要自造）：
- 记账支出分类：${记账支出分类}
- 记账入账分类：${记账入账分类}
- 记账不计入收支分类：${记账不计入收支分类}
- 运动类型：${运动类型}
- 人情方向：送出、收到
- 钓鱼鱼种：${钓鱼鱼种}
- 生日历法：公历、农历

通用规则：
- 不要输出 date 字段；日期由前端固定为今天。
- 不要输出 note 字段；备注由前端原样保存用户口述文本。
- 金额、时长、斤数只保留数字。
- 分类不存在时使用“其他”，不要自造分类。
- 只输出新增，不要修改或删除。
- 如果无法判断模块，返回空数组 []。
- 输出必须是 JSON 数组，例如 [{"module":"记账","direction":"支出","category":"餐饮","amount":38.5}]。
```

## 占位符说明

| 占位符 | 运行时来源 | `AiOptions` 字段 | 系统选项来源 | 为空时默认值 |
| --- | --- | --- | --- | --- |
| `${记账支出分类}` | 启用的记账分类中 `usageType = 支出` 的名称 | `ledgerExpenseCategories` | `OptionKind.LEDGER_CATEGORY` | `其他` |
| `${记账入账分类}` | 启用的记账分类中 `usageType = 入账` 的名称 | `ledgerIncomeCategories` | `OptionKind.LEDGER_CATEGORY` | `其他` |
| `${记账不计入收支分类}` | 启用的记账分类中 `usageType = 不计入收支` 的名称 | `ledgerOtherCategories` | `OptionKind.LEDGER_CATEGORY` | `其他` |
| `${运动类型}` | 启用的运动类型名称 | `exerciseTypes` | `OptionKind.EXERCISE_TYPE` | `其他` |
| `${钓鱼鱼种}` | 启用的鱼种名称 | `fishSpecies` | `OptionKind.FISH_SPECIES` | `其他` |

说明：

- 多个选项之间用中文顿号 `、` 连接。
- `usageType` 会先经过 `OptionSeeds.normalizeUsage()` 归一化，再按上表过滤。
- “人情方向：送出、收到”和“生日历法：公历、农历”是固定选项，不是占位符。

## 不由 LLM 决定的字段

- `date`：由前端在解析时取 `System.currentTimeMillis()`，保证是今天的毫秒级时间戳。
- `note`：由前端保存用户最终文本。若用户在转文字弹窗中编辑过文本，则保存编辑后的内容；多条解析结果共用同一份原文。

## 填充示例

仅用于说明，实际内容以用户当前系统选项为准：

```text
当前系统选项（必须严格使用，不要自造）：
- 记账支出分类：餐饮、交通、买菜
- 记账入账分类：工资、奖金
- 记账不计入收支分类：借还款、理财
- 运动类型：跑步、跳绳、健身
- 人情方向：送出、收到
- 钓鱼鱼种：鲤鱼、鲫鱼、草鱼
- 生日历法：公历、农历
```
