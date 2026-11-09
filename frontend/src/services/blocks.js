// Bounded teaching interpreter: blocks are parsed as data, never evaluated as JavaScript.
export async function executeBlocks(
  blocks,
  onStep,
  signal,
  pause = (ms) => new Promise((resolve) => setTimeout(resolve, ms)),
) {
  const state = { x: 240, y: 180, angle: 0, speech: '', steps: 0 }
  const check = () => {
    if (signal?.aborted) throw new Error('运行已停止')
    if (state.steps >= 2000) throw new Error('执行超过 2000 步，已停止')
  }
  async function execute(text) {
    check()
    state.steps++
    let match
    if (text === '当绿旗被点击') {
      /* Start marker. */
    } else if ((match = text.match(/^移动\s*(-?\d+(?:\.\d+)?)\s*步$/))) {
      const distance = Math.max(-1000, Math.min(1000, Number(match[1])))
      state.x += Math.cos((state.angle * Math.PI) / 180) * distance
      state.y += Math.sin((state.angle * Math.PI) / 180) * distance
    } else if ((match = text.match(/^旋转\s*(-?\d+(?:\.\d+)?)\s*度$/)))
      state.angle = (state.angle + Number(match[1])) % 360
    else if ((match = text.match(/^说[「“"](.*)[」”"]$/))) state.speech = match[1]
    else if ((match = text.match(/^等待\s*(\d+(?:\.\d+)?)\s*秒$/)))
      await pause(Math.min(10, Number(match[1])) * 1000)
    else if (['如果碰到边缘', '如果碰到边缘就反弹'].includes(text)) {
      if (state.x < 20 || state.x > 460) state.angle = 180 - state.angle
      if (state.y < 20 || state.y > 340) state.angle = -state.angle
      state.x = Math.max(20, Math.min(460, state.x))
      state.y = Math.max(20, Math.min(340, state.y))
    } else if (text === '回到起点') {
      state.x = 240
      state.y = 180
      state.angle = 0
    } else throw new Error(`无法识别积木：${text}`)
    check()
    onStep({ ...state })
    await pause(80)
  }
  for (let i = 0; i < blocks.length; i++) {
    const repeat = blocks[i].match(/^重复\s*(\d+)\s*次$/)
    if (repeat || blocks[i] === '重复执行') {
      const count = repeat ? Number(repeat[1]) : 3
      if (!Number.isInteger(count) || count < 1 || count > 100)
        throw new Error('重复次数须为 1 至 100')
      if (i + 1 >= blocks.length) throw new Error('重复积木后需要一个动作积木')
      const command = blocks[++i]
      for (let n = 0; n < count; n++) await execute(command)
    } else await execute(blocks[i])
  }
  return state
}
