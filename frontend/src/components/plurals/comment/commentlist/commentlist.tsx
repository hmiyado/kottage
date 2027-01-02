import { convertCommentToProps } from '../comment/comment'
import CommentComponent from '../comment/comment'
import CommentForm from '../commentform/commentform'
import { Suspense, useEffect } from 'react'
import EntryRepository from '../../../../repository/entry/entryRepository'
import UserRepository from '../../../../repository/user/userRepository'
import useSWR from 'swr'
import ErrorBoundary from '../../errorboundary/errorboundary'
import CommentLoading from '../commentloading/commentloading'

const styles = {
  formContainer: ['border-t-1 border-border pt-[14px]'].join(' '),
}

// 非表示のコメントで一覧が埋まると、公開中のコメントが管理者から見えなくなる。
// それを避けるため、管理者にはサーバーの上限まで取得する
const adminCommentsLimit = 100

export default function CommentList({
  entrySerialNumber,
}: {
  entrySerialNumber: number
}): React.JSX.Element {
  // UserContext はアカウントのパネルを開くまで空なので、ここでも取得する
  const { data: currentUser, error: currentUserError } = useSWR(
    'currentUser',
    UserRepository.current,
    {
      suspense: false,
      shouldRetryOnError: false,
      revalidateOnFocus: false,
      revalidateOnReconnect: false,
    },
  )
  // セッションが切れて取得に失敗しても、SWR は前のデータを残す
  const isAdmin = !currentUserError && (currentUser?.isAdmin ?? false)

  const { data: fetched, mutate: mutateComments } = useSWR(
    `GET entries/${entrySerialNumber}/comments`,
    async () => ({
      comments: await EntryRepository.fetchComments(
        entrySerialNumber,
        isAdmin ? adminCommentsLimit : undefined,
      ),
      fetchedAsAdmin: isAdmin,
    }),
    {
      shouldRetryOnError: false,
    },
  )
  const items = (fetched?.comments.items ?? [])
    // ログアウトした直後の、取得し直す前の一覧にも出さない
    .filter((comment) => isAdmin || !comment.hidden)
    .sort((a, b) => a.id - b.id)

  // 一覧の内容は管理者かどうかで変わるので、取得したときと違えば取得し直す
  const fetchedAsAdmin = fetched?.fetchedAsAdmin
  useEffect(() => {
    if (fetchedAsAdmin !== undefined && fetchedAsAdmin !== isAdmin) {
      mutateComments()
    }
  }, [fetchedAsAdmin, isAdmin, mutateComments])

  const changeHidden = async (commentId: number, hidden: boolean) => {
    const updated = await EntryRepository.setCommentHidden(
      entrySerialNumber,
      commentId,
      hidden,
    )
    await mutateComments(
      (current) =>
        current && {
          ...current,
          comments: {
            ...current.comments,
            items: current.comments.items.map((v) =>
              v.id === updated.id ? updated : v,
            ),
          },
        },
      { revalidate: false },
    )
  }

  return (
    <div>
      {items.map((comment) => (
        <CommentComponent
          key={comment.id}
          comment={convertCommentToProps(comment)}
          onHiddenChange={
            isAdmin ? (hidden) => changeHidden(comment.id, hidden) : undefined
          }
        />
      ))}
      <div className={styles.formContainer}>
        <ErrorBoundary>
          <Suspense fallback={<CommentLoading label="送信中" />}>
            <CommentForm entrySerialNumber={entrySerialNumber} />
          </Suspense>
        </ErrorBoundary>
      </div>
    </div>
  )
}
