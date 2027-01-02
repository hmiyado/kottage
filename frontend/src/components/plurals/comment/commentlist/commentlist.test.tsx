import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import {
  act,
  cleanup,
  fireEvent,
  render,
  screen,
  waitFor,
} from '@testing-library/react'
import { Suspense } from 'react'
import { SWRConfig, useSWRConfig } from 'swr'
import CommentList from './commentlist'
import EntryRepository from '../../../../repository/entry/entryRepository'
import UserRepository from '../../../../repository/user/userRepository'
import { Comment, Comments } from '../../../../repository/openapi/generated'

vi.mock('../../../../repository/entry/entryRepository', () => ({
  default: {
    fetchComments: vi.fn(),
    setCommentHidden: vi.fn(),
    createComment: vi.fn(),
  },
}))
vi.mock('../../../../repository/user/userRepository', () => ({
  default: { current: vi.fn() },
}))

const comment = (id: number, hidden: boolean): Comment => ({
  id,
  entrySerialNumber: 1,
  name: `name${id}`,
  body: `body${id}`,
  createdAt: new Date('2021-11-23T14:31:20+0000'),
  hidden,
})
const user = (isAdmin: boolean) => ({
  id: 1,
  screenName: 'user',
  accountLinks: [],
  isAdmin,
})

const fetchComments = vi.mocked(EntryRepository.fetchComments)
const setCommentHidden = vi.mocked(EntryRepository.setCommentHidden)
const createComment = vi.mocked(EntryRepository.createComment)
const current = vi.mocked(UserRepository.current)

function SignOutButton() {
  const { mutate } = useSWRConfig()
  return (
    <button onClick={() => mutate('currentUser', null, { revalidate: false })}>
      sign out
    </button>
  )
}

function SignInButton() {
  const { mutate } = useSWRConfig()
  return (
    <button
      onClick={() => mutate('currentUser', user(true), { revalidate: false })}
    >
      sign in
    </button>
  )
}

function ReloadUserButton() {
  const { mutate } = useSWRConfig()
  return <button onClick={() => mutate('currentUser')}>reload user</button>
}

const renderList = () =>
  act(async () => {
    render(
      <SWRConfig value={{ suspense: true, provider: () => new Map() }}>
        <SignOutButton />
        <SignInButton />
        <ReloadUserButton />
        <Suspense fallback={null}>
          <CommentList entrySerialNumber={1} />
        </Suspense>
      </SWRConfig>,
    )
  })

beforeEach(() => {
  fetchComments.mockResolvedValue({
    totalCount: 2,
    items: [comment(2, true), comment(1, false)],
  })
})
afterEach(() => {
  cleanup()
  vi.resetAllMocks()
})

describe('CommentList', () => {
  test('should not show moderation buttons when not signed in', async () => {
    current.mockRejectedValue(new Error('401'))
    await renderList()
    expect(await screen.findByText('body1')).toBeTruthy()
    expect(screen.queryByText('非表示にする')).toBeNull()
  })

  test('should not show moderation buttons to a non-admin user', async () => {
    current.mockResolvedValue(user(false))
    await renderList()
    expect(await screen.findByText('body1')).toBeTruthy()
    expect(screen.queryByText('非表示にする')).toBeNull()
  })

  test('should show hidden comments with a label to an admin', async () => {
    current.mockResolvedValue(user(true))
    await renderList()
    expect(await screen.findByText('再表示する')).toBeTruthy()
    expect(screen.getByText('非表示にする')).toBeTruthy()
    expect(screen.getByText('非表示')).toBeTruthy()
    expect(screen.getByText('body2')).toBeTruthy()
  })

  test('should hide a comment', async () => {
    current.mockResolvedValue(user(true))
    setCommentHidden.mockResolvedValue(comment(1, true))
    await renderList()
    fireEvent.click(await screen.findByText('非表示にする'))
    await waitFor(() =>
      expect(screen.getAllByText('再表示する')).toHaveLength(2),
    )
    expect(setCommentHidden).toHaveBeenCalledWith(1, 1, true)
  })

  test('should show an error when the change fails', async () => {
    current.mockResolvedValue(user(true))
    setCommentHidden.mockRejectedValue(new Error('500'))
    await renderList()
    fireEvent.click(await screen.findByText('非表示にする'))
    expect((await screen.findByRole('alert')).textContent).toBe(
      '変更できませんでした。',
    )
    expect(screen.getByText('非表示にする')).toBeTruthy()
  })

  test('should tell that the comment is being sent', async () => {
    current.mockRejectedValue(new Error('401'))
    let resolveCreate: (v: Comment) => void = () => {}
    createComment.mockReturnValue(
      new Promise((resolve) => {
        resolveCreate = resolve
      }),
    )
    await renderList()
    fireEvent.change(await screen.findByLabelText('名前'), {
      target: { value: 'name' },
    })
    fireEvent.change(screen.getByLabelText('本文'), {
      target: { value: 'body' },
    })
    await act(async () => {
      fireEvent.click(screen.getByText('送信する'))
    })
    expect(screen.getByRole('status')).toHaveTextContent('送信中')
    await act(async () => {
      resolveCreate(comment(3, false))
    })
    await waitFor(() => expect(screen.queryByRole('status')).toBeNull())
  })

  test('should drop hidden comments and refetch after sign-out', async () => {
    current.mockResolvedValue(user(true))
    await renderList()
    await screen.findByText('body2')
    const calls = fetchComments.mock.calls.length
    await act(async () => {
      fireEvent.click(screen.getByText('sign out'))
    })
    expect(screen.queryByText('body2')).toBeNull()
    expect(screen.queryByText('非表示にする')).toBeNull()
    expect(fetchComments.mock.calls.length).toBeGreaterThan(calls)
  })

  test('should refetch as an admin when signed in during the first fetch', async () => {
    current.mockRejectedValue(new Error('401'))
    let resolveFirst: (v: Comments) => void = () => {}
    fetchComments.mockReturnValueOnce(
      new Promise((resolve) => {
        resolveFirst = resolve
      }),
    )
    await renderList()
    expect(fetchComments).toHaveBeenCalledWith(1, undefined)
    // 初回のコメント取得後に SWR が currentUser を再検証しても、サインイン済みの状態を返す
    current.mockResolvedValue(user(true))
    await act(async () => {
      fireEvent.click(screen.getByText('sign in'))
    })
    await act(async () => {
      resolveFirst({ totalCount: 1, items: [comment(1, false)] })
    })
    expect(await screen.findByText('body2')).toBeTruthy()
    expect(fetchComments).toHaveBeenLastCalledWith(1, 100)
  })

  test('should not treat the user as an admin after the session expires', async () => {
    current.mockResolvedValueOnce(user(true))
    current.mockRejectedValue(new Error('401'))
    await renderList()
    await screen.findByText('body2')
    await act(async () => {
      fireEvent.click(screen.getByText('reload user'))
    })
    await waitFor(() => expect(screen.queryByText('body2')).toBeNull())
    expect(screen.queryByText('非表示にする')).toBeNull()
  })
})
