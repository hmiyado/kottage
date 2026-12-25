import { afterEach, expect, test, vi } from 'vitest'
import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import SignInForm from './signinform'

afterEach(() => {
  cleanup()
})

test.each`
  id      | password      | disabled
  ${''}   | ${''}         | ${true}
  ${'id'} | ${''}         | ${true}
  ${''}   | ${'password'} | ${true}
  ${'id'} | ${'password'} | ${false}
`(
  'should be disabled=$disabled when id=$id password=$password',
  ({ id, password, disabled }) => {
    render(
      <SignInForm
        onSignInClicked={() => {
          /* empty */
        }}
        onSignUpClicked={() => {
          /* empty */
        }}
      />,
    )
    fireEvent.change(screen.getByLabelText('ID'), { target: { value: id } })
    fireEvent.change(screen.getByLabelText('パスワード'), {
      target: { value: password },
    })

    if (disabled) {
      expect(screen.getByText('ログイン')).toBeDisabled()
      expect(screen.getByText('新規登録')).toBeDisabled()
    } else {
      expect(screen.getByText('ログイン')).toBeEnabled()
      expect(screen.getByText('新規登録')).toBeEnabled()
    }
  },
)

test('should get id and password when sign in', () => {
  const mockSignInClicked = vi.fn((id: string, password: string): string => {
    return `sign in ${id} ${password}`
  })
  const mockSignUpClicked = vi.fn((id: string, password: string): string => {
    return `sign up ${id} ${password}`
  })
  render(
    <SignInForm
      onSignInClicked={mockSignInClicked}
      onSignUpClicked={mockSignUpClicked}
    />,
  )
  fireEvent.change(screen.getByLabelText('ID'), { target: { value: 'id' } })
  fireEvent.change(screen.getByLabelText('パスワード'), {
    target: { value: 'password' },
  })

  fireEvent.click(screen.getByText('ログイン'))
  expect(mockSignInClicked).toHaveReturnedWith('sign in id password')

  fireEvent.click(screen.getByText('新規登録'))
  expect(mockSignUpClicked).toHaveReturnedWith('sign up id password')
})
