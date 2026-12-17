package com.yuanbao.trpgtoolbox.core

import java.security.SecureRandom
import java.util.Random

/**
 * 骰子表达式解析器（递归下降）。
 * 支持：NdM、+/-常数、括号、kh/kl/k 取高取低、
 * COC7 奖惩骰 b/p、DND 优势/劣势中文写法。
 * 每颗骰保留出目与"是否被取用"，供无动画场景下的结果追溯。
 */
class DiceSyntaxException(message: String) : IllegalArgumentException(message)

enum class KeepMode { ALL, HIGHEST, LOWEST }

data class DieRoll(
    val faces: Int,
    val value: Int,
    val kept: Boolean = true,
    val tag: String = ""
)

data class RollResult(
    val expression: String,
    val dice: List<DieRoll>,
    val modifier: Int,
    val total: Int,
    val detail: String,
    val notes: List<String> = emptyList()
) {
    /** 被取用的骰子（优势/劣势/奖惩骰下，用于自然 20 / 大成功判定） */
    val keptDice: List<DieRoll> get() = dice.filter { it.kept }
}

class DiceRoller(private val random: Random = SecureRandom()) {

    fun roll(expression: String): RollResult {
        val original = expression.trim()
        if (original.isEmpty()) throw DiceSyntaxException("表达式为空")
        val normalized = normalize(original)
        return Parser(normalized, original, random).parse()
    }

    /** 中文优劣势写法归一化为标准 keep 语法 */
    fun normalize(e: String): String {
        var s = e.trim().lowercase().replace(" ", "").replace("＋", "+").replace("－", "-")
        s = ADV.replace(s) { m ->
            val c = (m.groupValues[1].ifEmpty { "1" }.toIntOrNull() ?: 1) * 2
            "${c}d${m.groupValues[2]}kh1"
        }
        s = DIS.replace(s) { m ->
            val c = (m.groupValues[1].ifEmpty { "1" }.toIntOrNull() ?: 1) * 2
            "${c}d${m.groupValues[2]}kl1"
        }
        return s
    }

    private data class Spec(
        val count: Int, val faces: Int,
        val keepMode: KeepMode = KeepMode.ALL, val keepN: Int = 0,
        val cocBonus: Int = 0, val cocPenalty: Int = 0
    )

    private sealed class Node {
        data class Dice(val spec: Spec) : Node()
        data class Const(val value: Int) : Node()
        data class Bin(val op: Char, val left: Node, val right: Node) : Node()
    }

    private class Parser(
        private val text: String,
        private val original: String,
        private val random: Random
    ) {
        private var pos = 0
        private var modifier = 0
        private val diceOut = mutableListOf<DieRoll>()
        private val notes = mutableListOf<String>()

        private fun atEnd() = pos >= text.length
        private fun peek(): Char? = text.getOrNull(pos)
        private fun eat(c: Char): Boolean = if (peek() == c) { pos++; true } else false
        private fun next(faces: Int) = random.nextInt(faces) + 1

        private fun readNumber(): Int? {
            val st = pos
            while (peek()?.isDigit() == true) pos++
            return if (pos == st) null else text.substring(st, pos).toIntOrNull()
        }

        private fun parseExpr(): Node {
            var node = parseTerm()
            while (true) {
                when (peek()) {
                    '+' -> { pos++; node = Node.Bin('+', node, parseTerm()) }
                    '-' -> { pos++; node = Node.Bin('-', node, parseTerm()) }
                    else -> return node
                }
            }
        }

        private fun parseTerm(): Node {
            if (eat('(')) {
                val n = parseExpr()
                if (!eat(')')) throw DiceSyntaxException("缺少右括号")
                return n
            }
            return parseAtom()
        }

        private fun parseAtom(): Node {
            val st = pos
            while (peek()?.isDigit() == true) pos++
            val countStr = text.substring(st, pos)
            if (peek() == 'd') {
                pos++
                val fStart = pos
                while (peek()?.isDigit() == true) pos++
                if (fStart == pos) throw DiceSyntaxException("d 后面缺少面数: $original")
                val faces = text.substring(fStart, pos).toInt()
                val count = countStr.ifEmpty { "1" }.toInt()
                return Node.Dice(parseMods(count, faces))
            }
            if (countStr.isEmpty()) throw DiceSyntaxException("位置 $pos 需要数字或骰式: $original")
            return Node.Const(countStr.toInt())
        }

        private fun parseMods(count: Int, faces: Int): Spec {
            var keepMode = KeepMode.ALL
            var keepN = 0
            var bonus = 0
            var penalty = 0
            while (true) {
                when (peek()) {
                    'k' -> {
                        pos++
                        keepMode = if (eat('l')) KeepMode.LOWEST else { eat('h'); KeepMode.HIGHEST }
                        keepN = readNumber() ?: 1
                    }
                    'b' -> { pos++; bonus += readNumber() ?: 1 }
                    'p' -> { pos++; penalty += readNumber() ?: 1 }
                    else -> break
                }
            }
            if (count !in 1..100) throw DiceSyntaxException("骰子数量需在 1..100")
            if (faces !in 2..1000) throw DiceSyntaxException("骰子面数需在 2..1000")
            if (bonus > 2 || penalty > 2) throw DiceSyntaxException("COC 奖惩骰最多 2 个")
            return Spec(count, faces, keepMode, keepN, bonus, penalty)
        }

        fun parse(): RollResult {
            val root = parseExpr()
            if (!atEnd()) throw DiceSyntaxException("位置 $pos 处有多余字符: ${text.substring(pos)}")
            val total = eval(root)
            val shown = diceOut.joinToString(" ") { d ->
                val mark = if (d.kept) "" else "✗"
                val tag = if (d.tag.isEmpty()) "" else "(${d.tag})"
                "$mark${d.value}$tag"
            }
            val modText = if (modifier == 0) "" else if (modifier > 0) " +$modifier" else " $modifier"
            val detail = if (diceOut.isEmpty()) "$modifier" else "[$shown]$modText = $total"
            return RollResult(original, diceOut.toList(), modifier, total, detail, notes.toList())
        }

        private fun eval(n: Node): Int = when (n) {
            is Node.Const -> { modifier += n.value; n.value }
            is Node.Dice -> rollSpec(n.spec)
            is Node.Bin -> if (n.op == '+') eval(n.left) + eval(n.right) else eval(n.left) - eval(n.right)
        }

        private fun rollSpec(s: Spec): Int {
            if (s.faces == 100 && (s.cocBonus > 0 || s.cocPenalty > 0)) return rollCoc(s)
            val rolls = (1..s.count).map { DieRoll(s.faces, next(s.faces)) }.toMutableList()
            if (s.keepMode != KeepMode.ALL && s.keepN in 1 until s.count) {
                val order = rolls.indices.sortedByDescending { rolls[it].value }
                val keepIdx = when (s.keepMode) {
                    KeepMode.HIGHEST -> order.take(s.keepN)
                    KeepMode.LOWEST -> order.takeLast(s.keepN)
                    else -> order
                }.toSet()
                rolls.indices.forEach { i -> if (i !in keepIdx) rolls[i] = rolls[i].copy(kept = false) }
                notes.add(if (s.keepMode == KeepMode.HIGHEST) "取高 ${s.keepN} 颗" else "取低 ${s.keepN} 颗")
            }
            diceOut.addAll(rolls)
            return rolls.filter { it.kept }.sumOf { it.value }
        }

        /** COC7 奖励骰/惩罚骰：额外十位骰，奖励取最低、惩罚取最高，1:1 抵消 */
        private fun rollCoc(s: Spec): Int {
            val net = s.cocBonus - s.cocPenalty
            if (net == 0) {
                notes.add("奖惩骰抵消，按普通 d100")
                val v = next(100)
                diceOut.add(DieRoll(100, v))
                return v
            }
            val units = next(10) - 1
            val tensCount = 1 + kotlin.math.abs(net)
            val tens = (1..tensCount).map { next(10) - 1 }
            val chosen = if (net > 0) tens.minOrNull()!! else tens.maxOrNull()!!
            var marked = false
            tens.forEach { t ->
                val keep = t == chosen && !marked
                if (keep) marked = true
                diceOut.add(DieRoll(10, t, keep, "十位"))
            }
            diceOut.add(DieRoll(10, units, true, "个位"))
            notes.add(if (net > 0) "奖励骰×$net，十位取最低" else "惩罚骰×${-net}，十位取最高")
            var v = chosen * 10 + units
            if (v == 0) v = 100
            return v
        }
    }

    companion object {
        private val ADV = Regex("""(\d*)d(\d+)优势""")
        private val DIS = Regex("""(\d*)d(\d+)劣势""")
    }
}
