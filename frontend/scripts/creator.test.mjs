import test from 'node:test'
import assert from 'node:assert/strict'
import { executeBlocks } from '../src/services/blocks.js'
test('movement, rotation, repetition and bounce produce real stage coordinates', async () => {
  const result = await executeBlocks(
    ['当绿旗被点击', '重复 3 次', '移动 10 步', '旋转 90 度', '移动 20 步', '说「完成」'],
    () => {},
    null,
    async () => {},
  )
  assert.equal(result.x, 270)
  assert.equal(result.y, 200)
  assert.equal(result.speech, '完成')
  const bounce = await executeBlocks(
    ['移动 300 步', '如果碰到边缘就反弹', '移动 10 步'],
    () => {},
    null,
    async () => {},
  )
  assert.equal(bounce.x, 450)
  assert.equal(bounce.angle, 180)
})
test('unsupported blocks, unbounded repetitions and stopped scripts fail explicitly', async () => {
  await assert.rejects(
    executeBlocks(['重复 10000 次', '移动 10 步'], () => {}, null),
    /1 至 100/,
  )
  await assert.rejects(
    executeBlocks(['重复 3 次'], () => {}, null),
    /需要一个动作/,
  )
  await assert.rejects(
    executeBlocks(['alert(document.cookie)'], () => {}, null),
    /无法识别/,
  )
  const abort = new AbortController()
  abort.abort()
  await assert.rejects(
    executeBlocks(['移动 10 步'], () => {}, abort.signal),
    /停止/,
  )
})
