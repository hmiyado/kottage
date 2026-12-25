import { afterEach, expect, test, vi } from 'vitest'
import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import Account from './account'

vi.mock('./userform/userform', () => ({
  default: () => <input aria-label="ID" />,
}))

const avatar = () => screen.getByRole('button', { name: 'ログインフォーム' })
const field = () => screen.queryByLabelText('ID')

afterEach(() => {
  cleanup()
})

test('should toggle the panel with the avatar', () => {
  render(<Account />)
  expect(field()).toBeNull()
  expect(avatar()).toHaveAttribute('aria-expanded', 'false')

  fireEvent.click(avatar())
  expect(field()).not.toBeNull()
  expect(avatar()).toHaveAttribute('aria-expanded', 'true')

  fireEvent.click(avatar())
  expect(field()).toBeNull()
})

test('should close with Escape and return focus to the avatar', () => {
  render(<Account />)
  fireEvent.click(avatar())
  field()!.focus()

  fireEvent.keyDown(field()!, { key: 'Escape', isComposing: true })
  expect(field()).not.toBeNull()

  fireEvent.keyDown(field()!, { key: 'Escape' })
  expect(field()).toBeNull()
  expect(avatar()).toHaveFocus()
})

test('should close only when the outside is pressed', () => {
  render(<Account />)
  fireEvent.click(avatar())

  fireEvent.pointerDown(field()!)
  expect(field()).not.toBeNull()

  fireEvent.pointerDown(document.body)
  expect(field()).toBeNull()
})
