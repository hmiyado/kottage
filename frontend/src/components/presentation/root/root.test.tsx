import { afterEach, expect, test } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import Root from './root'

const entries = [2, 1].map((serialNumber) => ({
  serialNumber,
  title: `title${serialNumber}`,
  body: `body${serialNumber}`,
  time: '2021-11-23T23:31:20+09:00',
  author: 'name',
  commentsCount: 0,
}))

const markedTitles = (container: HTMLElement) =>
  [...container.querySelectorAll('mark')].map((e) => e.textContent)

afterEach(() => {
  cleanup()
})

test.each([undefined, 1])(
  'should mark only the latest entry when currentPage=%s',
  (currentPage) => {
    const { container } = render(
      <Root pageCount={2} currentPage={currentPage} entries={entries} />,
    )
    expect(markedTitles(container)).toEqual(['title2'])
    expect(screen.getByText('body1')).toBeInTheDocument()
  },
)

test('should not mark entries on older pages', () => {
  const { container } = render(
    <Root pageCount={2} currentPage={2} entries={entries} />,
  )
  expect(markedTitles(container)).toEqual([])
  expect(screen.getByText('2')).toHaveAttribute('aria-current', 'page')
})
