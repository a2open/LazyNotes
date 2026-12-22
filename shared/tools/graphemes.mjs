// 从 Unicode 17.0.0 UCD 目录生成共享字素属性表。运行 node tools/graphemes.mjs <目录>。
import { readFileSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'

const types = ['Other', 'CR', 'LF', 'Control', 'Extend', 'ZWJ', 'Regional_Indicator',
    'Prepend', 'SpacingMark', 'L', 'V', 'T', 'LV', 'LVT']
const indic = ['None', 'Consonant', 'Extend', 'Linker']
// 用数组下标编码属性，向上取整得到所需位数。例如 14 种断字属性需要 4 位。
// 两组枚举之外再留 1 位表示扩展象形字符，同一码点可以同时具有三类属性。
const gcbBits = Math.ceil(Math.log2(types.length))
const indicBits = Math.ceil(Math.log2(indic.length))
const flagBits = gcbBits + indicBits + 1
if (flagBits > 8) throw Error('字素属性超过单字节容量')
const pictographic = 1 << (flagBits - 1)
const props = new Uint8Array(0x110000)
// 三份 UCD 文件分别提供字素断开属性、扩展象形标记和印度文字连接属性。
// 各字段占用不同的位，按位或即可合并。未列出的码点沿用零值 Other、None 和无标记。
for (const name of ['auxiliary/GraphemeBreakProperty.txt', 'emoji/emoji-data.txt', 'DerivedCoreProperties.txt']) {
    const data = readFileSync(join(process.argv[2], name), 'utf8')
    if (!data.slice(0, 500).includes('17.0')) throw Error(name)
    for (const line of data.split('\n')) {
        const [range, key, value] = line.split('#')[0].split(';').map(s => s.trim())
        if (!range) continue
        const bits = key === 'Extended_Pictographic' ? pictographic :
            key === 'InCB' ? indic.indexOf(value) << gcbBits :
            name.startsWith('auxiliary') ? types.indexOf(key) : 0
        if (bits < 0) throw Error(line)
        // 韩文 LV、LVT 由 Kotlin 按码点计算，避免为周期性交替的音节生成大量区间。
        if (!bits || key === 'LV' || key === 'LVT') continue
        const [start, end = start] = range.split('..').map(s => parseInt(s, 16))
        for (let i = start; i <= end; i++) props[i] |= bits
    }
}
// 只记录连续相同属性的首个码点，下一个起点就是当前区间的排他上界。
// 首次比较时 props[-1] 为 undefined，因此即使首项属性为零也会保留 U+0000。
const ranges = []
for (let i = 0; i < props.length; i++) {
    if (props[i] !== props[i - 1]) ranges.push((i << flagBits) | props[i])
}
const lines = ['package com.lazynotes.shared.tags', '',
    '// 由 tools/graphemes.mjs 根据 Unicode 17.0.0 生成，许可见 shared/UNICODE-LICENSE.txt。',
    '// 每项从高位到低位：[区间起始码点 | 扩展象形标记 1 位 | InCB ' + indicBits + ' 位 | GCB ' + gcbBits + ' 位]。',
    '// 右移 GRAPHEME_FLAG_BITS 得到区间起点，按位与 GRAPHEME_FLAG_MASK 取出全部属性。',
    '// GCB_MASK 提取字素断开属性，INCB_MASK 提取印度文字连接属性。INCB 常量已左移，可直接比较。',
    '// EXTENDED_PICTOGRAPHIC 是独立标记，与属性按位与后非零表示该码点是扩展象形字符。',
    'internal const val GRAPHEME_FLAG_BITS = ' + flagBits,
    'internal const val GRAPHEME_FLAG_MASK = ' + ((1 << flagBits) - 1),
    'internal const val GCB_MASK = ' + ((1 << gcbBits) - 1),
    'internal const val INCB_MASK = ' + (((1 << indicBits) - 1) << gcbBits),
    'internal const val EXTENDED_PICTOGRAPHIC = ' + pictographic, '']
for (const [i, type] of types.entries()) lines.push('internal const val GCB_' + type.toUpperCase() + ' = ' + i)
for (const [i, type] of indic.entries()) lines.push('internal const val INCB_' + type.toUpperCase() + ' = ' + (i << gcbBits))
lines.push('', 'internal val graphemeRanges = intArrayOf(')
for (let i = 0; i < ranges.length; i += 10) lines.push('    ' + ranges.slice(i, i + 10).join(', ') + ',')
lines.push(')', '')
writeFileSync(new URL('../shared/src/commonMain/kotlin/com/lazynotes/shared/tags/GraphemeData.kt', import.meta.url), lines.join('\n'))
