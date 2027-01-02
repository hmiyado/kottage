import EntryComponent, { EntryProps } from '../../plurals/entry/entry'
import CommentList from '../../plurals/comment/commentlist/commentlist'
import { Suspense, useContext } from 'react'
import CommentLoading from '../../plurals/comment/commentloading/commentloading'
import ErrorBoundary from '../../plurals/errorboundary/errorboundary'
import ContentRow from '../../plurals/template/contentrow/contentrow'
import Button from '../../pieces/button/button'
import UserContext from '../../../context/user'
import EntryRepository from '../../../repository/entry/entryRepository'

const styles = {
  deleteButtonContainer: ['mb-[56px]'].join(' '),
  comments: ['mb-[56px]'].join(' '),
}

export default function Entries({
  entry,
  isLatest,
}: {
  entry: EntryProps
  isLatest?: boolean
}): React.JSX.Element {
  const { user } = useContext(UserContext)

  const handleDelete = () => {
    const shouldDelete = window.confirm(
      'この記事を削除しますか？ この操作は取り消せません。',
    )
    if (!shouldDelete) {
      return
    }
    EntryRepository.deleteEntry(entry.serialNumber)
    window.location.href = '/'
  }

  return (
    <>
      <EntryComponent props={entry} isLatest={isLatest} />
      <ContentRow>
        {user !== null && (
          <div className={styles.deleteButtonContainer}>
            <Button text="削除する" variant="danger" onClick={handleDelete} />
          </div>
        )}
        <section className={styles.comments}>
          <h3 className="sentence-section-title">コメント</h3>
          <ErrorBoundary>
            <Suspense fallback={<CommentLoading label="読み込み中" />}>
              <CommentList entrySerialNumber={entry.serialNumber} />
            </Suspense>
          </ErrorBoundary>
        </section>
      </ContentRow>
    </>
  )
}
