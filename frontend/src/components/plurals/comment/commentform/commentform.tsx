import { isEmptyOrBlank } from '../../entryform/entryform'
import { useState } from 'react'
import EntryRepository from '../../../../repository/entry/entryRepository'
import useSWR, { useSWRConfig } from 'swr'
import Button from '../../../pieces/button/button'
import TextArea from '../../../pieces/textarea/textarea'
import TextField from '../../../pieces/textfield/textfiled'

const styles = {
  container: ['flex flex-col gap-y-[14px]'].join(' '),
  footer: ['flex flex-wrap gap-[10px]'].join(' '),
}

export default function CommentForm({
  entrySerialNumber,
}: {
  entrySerialNumber: number
}): React.JSX.Element {
  const [name, updateTitle] = useState('')
  const [body, updateBody] = useState('')
  const [submittig, updateSubmitting] = useState(false)
  const submittable =
    !isEmptyOrBlank(name) && !isEmptyOrBlank(body) && !submittig

  const { mutate } = useSWRConfig()
  useSWR(
    submittig ? `POST entries/${entrySerialNumber}/comments` : null,
    async () => {
      try {
        await EntryRepository.createComment(entrySerialNumber, name, body)
        updateBody('')
      } catch {
        // do nothing
      } finally {
        mutate(`GET entries/${entrySerialNumber}/comments`)
        updateSubmitting(false)
      }
    },
  )

  return (
    <div className={styles.container}>
      <TextField
        label="名前"
        value={name}
        onChange={(e) => {
          const newTitle = e.target.value
          updateTitle(newTitle)
        }}
      />
      <TextArea
        label="本文"
        value={body}
        onChange={(e) => {
          const newBody = e.currentTarget.value
          updateBody(newBody)
        }}
      />
      <div className={styles.footer}>
        <Button
          text="送信する"
          variant="primary"
          onClick={() => {
            updateSubmitting(true)
          }}
          disabled={!submittable}
        />
      </div>
    </div>
  )
}
