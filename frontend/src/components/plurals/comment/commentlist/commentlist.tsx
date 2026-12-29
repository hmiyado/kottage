import { convertCommentToProps } from '../comment/comment'
import CommentComponent from '../comment/comment'
import CommentForm from '../commentform/commentform'
import { Suspense, useEffect, useRef } from 'react'
import EntryRepository from '../../../../repository/entry/entryRepository'
import UserRepository from '../../../../repository/user/userRepository'
import useSWR from 'swr'
import ErrorBoundary from '../../errorboundary/errorboundary'
import CommentLoading from '../commentloading/commentloading'

const styles = {
  formContainer: ['border-t-1 border-border pt-[14px]'].join(' '),
}

export default function CommentList({
  entrySerialNumber,
}: {
  entrySerialNumber: number
}): React.JSX.Element {
  // UserContext はアカウントのパネルを開くまで空なので、ここでも取得する
  const { data: currentUser } = useSWR('currentUser', UserRepository.current, {
    suspense: false,
    shouldRetryOnError: false,
    revalidateOnFocus: false,
    revalidateOnReconnect: false,
  })
  const isAdmin = currentUser?.isAdmin ?? false

  const { data: fetchedComments, mutate: mutateComments } = useSWR(
    `GET entries/${entrySerialNumber}/comments`,
    () => EntryRepository.fetchComments(entrySerialNumber),
    {
      shouldRetryOnError: false,
    },
  )
  const comments = fetchedComments ?? {
    totalCount: 0,
    items: [],
  }
  const items = comments.items
    // ログアウトした直後の、取得し直す前の一覧にも出さない
    .filter((comment) => isAdmin || !comment.hidden)
    .sort((a, b) => a.id - b.id)

  // 一覧の内容は管理者かどうかで変わるので、切り替わったら取得し直す
  const previousIsAdmin = useRef(isAdmin)
  useEffect(() => {
    if (previousIsAdmin.current === isAdmin) {
      return
    }
    previousIsAdmin.current = isAdmin
    mutateComments()
  }, [isAdmin, mutateComments])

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
          items: current.items.map((v) => (v.id === updated.id ? updated : v)),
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
          <Suspense fallback={<CommentLoading />}>
            <CommentForm entrySerialNumber={entrySerialNumber} />
          </Suspense>
        </ErrorBoundary>
      </div>
    </div>
  )
}
