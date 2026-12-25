import EntryRepository from '../../../repository/entry/entryRepository'
import Button from '../../pieces/button/button'
import Entry, { EntryProps } from '../../plurals/entry/entry'
import EntryForm from '../../plurals/entryform/entryform'
import PageNavigation from '../../plurals/page/pagenavigation/pagenavigation'
import ContentRow from '../../plurals/template/contentrow/contentrow'
import OneColumn from '../../plurals/template/onecolumn/onecolumn'
import { useContext, useState } from 'react'
import UserContext, { User } from '../../../context/user'

const styles = {
  entryForm: ['mb-[28px]'].join(' '),
  pageNavigation: ['mb-[56px]'].join(' '),
}

export default function Root({
  pageCount,
  currentPage,
  entries,
}: {
  pageCount: number
  currentPage?: number
  entries: EntryProps[]
}): React.JSX.Element {
  const { user } = useContext(UserContext)
  const [showEntryForm, updateShowEntryForm] = useState(false)

  const entryForm = (_user: User, _showEntryForm: boolean) => {
    if (currentPage !== undefined) {
      // don't show entry form if current page is present
      return null
    }
    if (_user === null) {
      return null
    }
    if (_showEntryForm) {
      return (
        <EntryForm
          onSubmit={(title, body) => {
            EntryRepository.createEntry(title, body)
            updateShowEntryForm(false)
          }}
          onCancel={() => {
            const shouldCancel = window.confirm(
              '編集をやめますか？ 編集中の内容は失われます。',
            )
            if (shouldCancel) {
              updateShowEntryForm(false)
            }
          }}
        />
      )
    } else {
      return (
        <Button
          text="作成する"
          variant="primary"
          onClick={() => updateShowEntryForm(true)}
        />
      )
    }
  }

  const page = currentPage ?? 1
  const form = entryForm(user, showEntryForm)

  return (
    <OneColumn>
      {form ? (
        <ContentRow>
          <div className={styles.entryForm}>{form}</div>
        </ContentRow>
      ) : null}
      {entries.map((entry, index) => (
        <Entry
          key={entry.serialNumber}
          props={entry}
          isLatest={page === 1 && index === 0}
        />
      ))}
      <ContentRow>
        <div className={styles.pageNavigation}>
          <PageNavigation totalPages={pageCount} currentPage={page} />
        </div>
      </ContentRow>
    </OneColumn>
  )
}
