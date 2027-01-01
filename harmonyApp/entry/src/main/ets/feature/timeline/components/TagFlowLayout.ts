/** 气泡内标签占用的实际尺寸与各标签的左上角坐标，单位为 vp。 */
interface TagLayout extends MeasureResult {
  positions: Position[];
}

/** 按原顺序排布已限制单项宽度的标签，跨行时沿用上一行的最大高度。 */
export function layoutTags(sizes: MeasureResult[], maxWidth: number): TagLayout {
  const positions: Position[] = [];
  let width = 0;
  let x = 0;
  let y = 0;
  let rowHeight = 0;
  for (const size of sizes) {
    if (x > 0 && x + size.width > maxWidth) {
      y += rowHeight + 5;
      x = 0;
      rowHeight = 0;
    }
    positions.push({ x, y });
    width = Math.max(width, x + size.width);
    rowHeight = Math.max(rowHeight, size.height);
    x += size.width + 6;
  }
  return { width, height: y + rowHeight, positions };
}
