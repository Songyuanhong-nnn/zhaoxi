package com.zhaoxi.app.data

/**
 * v2.14：智能拆解标题本地 NLP 精炼。
 * 原则：默认改成简短的中文名词短语（如「论文投稿」「实验室组会」「实验报告」「高数作业」）；
 * 但绝不砍掉科目、专业、书名等必要限定（「高数作业」不能退化成「作业」）；
 * 只有极详尽的专名限定时允许保留稍长标题。离线、零延迟、结果确定。
 */
object TitleRefiner {
    private val LEAD_SHELLS = Regex("""^(我需要|我需要把|我要把|我要|我得|我想|记得|需要|麻烦|请)+""")
    private val LEAD_TIME = Regex("""^(今天|明天|后天)?(早上|上午|中午|下午|晚上|今晚)?\s*""")
    private val SHELL_TOKENS = listOf("的时候", "一下", "这个事情", "这件事", "这个事情")

    fun refine(raw: String, objectName: String? = null): String {
        var s = raw.trim()
        if (s.isEmpty()) return raw.trim()
        // 优先使用解析器已经抽出的对象名作为候选，前提是它是标题里出现的核心短语
        val obj = objectName?.trim().orEmpty()
        s = LEAD_TIME.replace(s, "")
        s = LEAD_SHELLS.replace(s, "")
        s = s.replace("关于", "")
        s = Regex("""的(?=[一-龥]{1,8}(会议|组会|考试|作业|报告))""").replaceFirst(s, "")
        s = s.replace("把", "")
        SHELL_TOKENS.forEach { s = s.replace(it, "") }
        s = s.trim('，', '。', '、', '；', ' ', '-', '：', ':')
        if (s.isBlank()) s = raw.trim()

        // 1) 「……投稿/提交/上传上去」→ 名词短语
        s = s.replace(Regex("""投稿(上去|下来|完了|完)?$"""), "投稿")
        s = s.replace(Regex("""提交(上去|下来|完了|完)?$"""), "提交")
        s = s.replace(Regex("""上传(上去|下来|完了|完)?$"""), "上传")
        s = s.replace(Regex("""投递(出去|上去)?$"""), "投递")

        // 2) 「开/参加 …组会/会议/讲座」→ 名词性会议名称
        Regex("""^(?:开|参加|开一个|开个)([一-龥A-Za-z0-9]{1,14}(?:大组会|组会|会议|班会|讲座|研讨会))$""").matchEntire(s)?.let { m ->
            s = m.groupValues[1]
        }

        // 3) 「交 XX 作业 / 交论文」→「XX 作业提交 / 论文提交」（费类 → 缴纳）
        Regex("""^交([一-龥A-Za-z0-9]{1,12})$""").matchEntire(s)?.let { m ->
            val noun = m.groupValues[1]
            if (noun.endsWith("费") || noun in listOf("学费", "房租", "押金", "账单")) s = noun + "缴纳"
            else if (noun.contains("作业") || noun.contains("论文") || noun.contains("报告") || noun.contains("材料") || noun.contains("表")) s = noun + "提交"
        }

        // 4) 「写 / 撰写 XX（报告/论文/总结/PPT）」→ 直接取名词本体
        Regex("""^(?:写|撰写)(?:一下)?([一-龥A-Za-z0-9]{1,12}(?:报告|论文|总结|计划书|PPT|ppt|简历|稿子|文案|说明书))$""").matchEntire(s)?.let { m ->
            s = m.groupValues[1]
        }

        // 5) 「去跑步 / 去健身 / 去旅行」→ 活动名词
        Regex("""^去(跑步|健身|游泳|运动|散步|体检|面试|实习)$""").matchEntire(s)?.let { m -> s = m.groupValues[1] }

        s = s.trim('，', '。', '、', '；', ' ', '-', '：', ':')
        s = s.replace(Regex("^\\d+(?:\\.\\d+)?(?:小时|分钟)"), "")
        s = s.replace(Regex("(.{1,10})投出去$"), "$1投稿")
        s = s.replace(Regex("(.{1,10}?)(?:上去|下来|出去|进去)$"), "$1")
        s = s.replace(Regex("(.{1,8})投$"), "$1投稿")
        return s.ifBlank { raw.trim().take(24) }
    }

    /** 兼容已有 SmartParser 已清洗过一遍的 title（避免重复加「提交」后缀）。 */
    fun refineSmart(title: String, objectName: String?): String {
        val out = refine(title, objectName)
        return out.ifBlank { objectName.orEmpty().ifBlank { title } }.take(24)
    }
}
