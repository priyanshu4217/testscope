import assert from 'node:assert/strict'
import { test } from 'node:test'
import { duration, simpleName, timeTicks } from './format.ts'

test('durations are readable', () => {
  assert.equal(duration(9.6), '10 s')
  assert.equal(duration(59.7), '1 min')
  assert.equal(duration(308), '5 min 8 s')
})

test('axis ticks are round and cover the largest value', () => {
  assert.deepEqual(timeTicks(308), [0, 120, 240, 360])
  assert.deepEqual(timeTicks(9), [0, 5, 10])
  assert.deepEqual(timeTicks(0), [0])
  assert.ok(timeTicks(1_000_000).length <= 6)
})

test('class names lose their package', () => {
  assert.equal(simpleName('shop.core.PayTest'), 'PayTest')
  assert.equal(simpleName('PayTest'), 'PayTest')
})
