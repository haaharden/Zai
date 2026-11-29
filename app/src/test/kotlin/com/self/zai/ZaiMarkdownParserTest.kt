package com.self.zai

import androidx.compose.ui.graphics.Color
import com.self.zai.ui.components.CalloutKind
import com.self.zai.ui.components.MdBlock
import com.self.zai.ui.components.MdInline
import com.self.zai.ui.components.TableAlign
import com.self.zai.ui.components.ZaiCodeHighlighter
import com.self.zai.ui.components.ZaiMarkdownParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZaiMarkdownParserTest {

    @Test
    fun parseBlocks_handlesHeadingsListsQuotesCodeAndStreamingFence() {
        val md = """
            # 今日日程
            
            > 提醒：下午有评审
            
            - 09:30 晨会
            - 14:00 产品评审
            1. 准备稿件
            2. 同步结论
            
            ---
            
            ```kotlin
            fun greet() = println("Hi Zai")
            ```
            
            ```bash
            echo "still streaming
        """.trimIndent()

        val blocks = ZaiMarkdownParser.parseBlocks(md)
        assertTrue(blocks[0] is MdBlock.Heading)
        assertEquals(1, (blocks[0] as MdBlock.Heading).level)
        assertEquals("今日日程", (blocks[0] as MdBlock.Heading).text)

        assertTrue(blocks[1] is MdBlock.Quote)
        assertEquals("提醒：下午有评审", (blocks[1] as MdBlock.Quote).text)

        assertTrue(blocks[2] is MdBlock.BulletItem)
        assertEquals("09:30 晨会", (blocks[2] as MdBlock.BulletItem).text)
        assertTrue(blocks[3] is MdBlock.BulletItem)

        assertTrue(blocks[4] is MdBlock.OrderedItem)
        assertEquals("1", (blocks[4] as MdBlock.OrderedItem).number)
        assertTrue(blocks[5] is MdBlock.OrderedItem)

        assertTrue(blocks[6] is MdBlock.HorizontalRule)

        val closedCode = blocks[7] as MdBlock.CodeBlock
        assertEquals("kotlin", closedCode.language)
        assertEquals("fun greet() = println(\"Hi Zai\")", closedCode.code)
        assertTrue(closedCode.isClosed)

        // Unclosed code fence during live streaming must still render gracefully without crashing
        val streamingCode = blocks[8] as MdBlock.CodeBlock
        assertEquals("bash", streamingCode.language)
        assertEquals("echo \"still streaming", streamingCode.code)
        assertFalse(streamingCode.isClosed)
    }

    @Test
    fun parseBlocks_handlesGfmTablesCalloutsAndTaskLists() {
        val md = """
            | 模型 | 速度 | 费用 |
            | :--- | :---: | ---: |
            | DeepSeek | 快 | 低 |
            | Claude | 中 | 高 |

            > [!TIP] 最佳实践
            > 先看表格再做决策

            - [x] 完成表格解析
            - [ ] 待补充公式
        """.trimIndent()

        val blocks = ZaiMarkdownParser.parseBlocks(md)
        assertEquals(4, blocks.size)

        val table = blocks[0] as MdBlock.Table
        assertEquals(listOf("模型", "速度", "费用"), table.headers)
        assertEquals(listOf(TableAlign.LEFT, TableAlign.CENTER, TableAlign.RIGHT), table.alignments)
        assertEquals(2, table.rows.size)
        assertEquals(listOf("DeepSeek", "快", "低"), table.rows[0])

        val callout = blocks[1] as MdBlock.Callout
        assertEquals(CalloutKind.TIP, callout.kind)
        assertEquals("最佳实践", callout.title)
        assertEquals("先看表格再做决策", callout.body)

        val doneTask = blocks[2] as MdBlock.TaskItem
        assertTrue(doneTask.checked)
        assertEquals("完成表格解析", doneTask.text)

        val openTask = blocks[3] as MdBlock.TaskItem
        assertFalse(openTask.checked)
        assertEquals("待补充公式", openTask.text)
    }

    @Test
    fun parseInlines_handlesFormattingLinksAndPreservesMathAsterisks() {
        val spans = ZaiMarkdownParser.parseInlines(
            "使用 **Zai** 和 `adb` 访问 [主页](https://github.com/haaharden/Zai)，*斜体*，~~删除~~，计算 2 * 3 * 4。",
        )

        assertTrue(spans.any { it == MdInline.Bold("Zai") })
        assertTrue(spans.any { it == MdInline.Code("adb") })
        assertTrue(spans.any { it == MdInline.Link("主页", "https://github.com/haaharden/Zai") })
        assertTrue(spans.any { it == MdInline.Italic("斜体") })
        assertTrue(spans.any { it == MdInline.Strike("删除") })
        // Math expression `2 * 3 * 4` should remain plain text rather than italicized
        assertTrue(spans.filterIsInstance<MdInline.Text>().any { it.value.contains("2 * 3 * 4") })
    }

    @Test
    fun buildInlineAnnotatedString_handlesNestedBoldCodeAndBoldLinksWithoutStrayMarkers() {
        val annotated = ZaiMarkdownParser.buildInlineAnnotatedString(
            text = "执行 **`adb devices`** 或访问 **[GitHub](https://github.com/haaharden/Zai)**，保留 \\*星号\\*。",
            inlineCodeBg = Color.LightGray,
            inlineCodeFg = Color.Blue,
            linkColor = Color.Blue,
        )

        val rendered = annotated.text
        assertFalse("Should not leak raw bold markers", rendered.contains("**"))
        assertFalse("Should not leak raw backticks", rendered.contains("`"))
        assertTrue(rendered.contains("adb devices"))
        assertTrue(rendered.contains("GitHub"))
        assertTrue(rendered.contains("*星号*"))
        assertTrue(annotated.spanStyles.isNotEmpty())
    }

    @Test
    fun codeHighlighter_producesStyledSpansAcrossLanguages() {
        val kt = ZaiCodeHighlighter.highlight(
            code = "@Composable\nfun greet(name: String) = println(\"Hi \$name\") // note",
            language = "kotlin",
            isDark = true,
        )
        assertTrue(kt.spanStyles.size >= 4)

        val json = ZaiCodeHighlighter.highlight(
            code = """{"ok": true, "count": 42, "msg": "done"}""",
            language = "json",
            isDark = false,
        )
        assertTrue(json.spanStyles.size >= 4)

        val diff = ZaiCodeHighlighter.highlight(
            code = "@@ -1,2 +1,2 @@\n-old\n+new",
            language = "diff",
            isDark = true,
        )
        assertTrue(diff.spanStyles.size >= 3)
    }
}
