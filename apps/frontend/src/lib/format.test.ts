import { describe, expect, it } from 'vitest'
import { isSupportedUiDate } from './format'

describe('isSupportedUiDate', () => {
  it.each([
    ['1900-01-01', true],
    ['2028-02-29', true],
    ['9999-12-31', true],
    ['1899-12-31', false],
    ['+10000-01-01', false],
    ['2027-02-29', false],
    ['', false],
  ])('validates the browser-supported date range for %s', (value, expected) => {
    expect(isSupportedUiDate(value)).toBe(expected)
  })
})
