import SegmentedButton from '../../pieces/segmentedbutton/segmentedbutton'
import Sentence from '../../pieces/sentence/sentence'
import { useState } from 'react'
import Button from '../../pieces/button/button'
import TextArea from '../../pieces/textarea/textarea'
import TextField from '../../pieces/textfield/textfiled'

export const isEmptyOrBlank = (str: string) => str.match(/^\s*$/) !== null

const styles = {
  container: ['flex flex-col gap-y-[14px]'].join(' '),
  footer: ['flex flex-wrap gap-[10px]'].join(' '),
}

type EditMode =
  | {
      id: 'edit'
      label: '編集'
    }
  | {
      id: 'preview'
      label: 'プレビュー'
    }

export default function EntryForm({
  onSubmit,
  onCancel,
}: {
  onSubmit: (title: string, body: string) => void
  onCancel: () => void
}): React.JSX.Element {
  const [title, updateTitle] = useState('')
  const [body, updateBody] = useState('')
  const [editMode, updateEditMode] = useState<EditMode>({
    id: 'edit',
    label: '編集',
  })
  const submittable = !isEmptyOrBlank(title) && !isEmptyOrBlank(body)

  const editEntry = () => {
    return (
      <>
        <TextField
          label="タイトル"
          value={title}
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
      </>
    )
  }
  const previewEntry = () => {
    return (
      <div>
        <Sentence title={title}>{body}</Sentence>
      </div>
    )
  }

  return (
    <div className={styles.container}>
      <SegmentedButton<EditMode>
        name={'editMode'}
        label={'表示の切り替え'}
        segments={[
          { id: 'edit', label: '編集' },
          { id: 'preview', label: 'プレビュー' },
        ]}
        defaultSegmentId={'edit'}
        onSelectedSegment={(segment) => updateEditMode(segment)}
      />
      {editMode.id === 'edit' ? editEntry() : previewEntry()}
      <div className={styles.footer}>
        <Button
          text="投稿する"
          variant="primary"
          onClick={() => onSubmit(title, body)}
          disabled={!submittable}
        />
        <Button text="キャンセル" onClick={onCancel} />
      </div>
    </div>
  )
}
