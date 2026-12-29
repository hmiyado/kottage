import { Comment as OpenApiComment } from '../../../../repository/openapi/generated'
import Button from '../../../pieces/button/button'
import Sentence from '../../../pieces/sentence/sentence'
import { useState } from 'react'
import {
  dateFormatter,
  formatDisplayTime,
} from '../../../../util/dateFormatter'

const styles = {
  comment: ['border-t-1 border-border py-[14px]'].join(' '),
  meta: [
    'flex flex-wrap gap-x-[12px] text-caption leading-[1.7] text-text-muted',
  ].join(' '),
  name: ['break-all'].join(' '),
  hiddenBody: ['opacity-60'].join(' '),
  footer: ['mt-[10px] flex flex-wrap items-center gap-[10px]'].join(' '),
  error: ['text-caption text-danger'].join(' '),
}

export interface CommentProps {
  name: string
  body: string
  createdAt: string
  hidden: boolean
}

export function convertCommentToProps(
  openapiComment: OpenApiComment,
): CommentProps {
  const { createdAt } = openapiComment
  return {
    name: openapiComment.name,
    body: openapiComment.body,
    createdAt: dateFormatter['YYYY-MM-DDThh:mm:ss+09:00'](createdAt),
    hidden: openapiComment.hidden,
  }
}

export default function Comment({
  comment,
  onHiddenChange,
}: {
  comment: CommentProps
  /** 渡したときだけ、非表示と再表示を切り替えるボタンを出す */
  onHiddenChange?: (hidden: boolean) => Promise<unknown>
}): React.JSX.Element {
  const [submitting, setSubmitting] = useState(false)
  const [failed, setFailed] = useState(false)

  const toggleHidden = async () => {
    setSubmitting(true)
    setFailed(false)
    try {
      await onHiddenChange?.(!comment.hidden)
    } catch {
      setFailed(true)
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <article className={styles.comment}>
      <div className={styles.meta}>
        <span className={styles.name}>{comment.name}</span>
        <time dateTime={comment.createdAt}>
          {formatDisplayTime(comment.createdAt)}
        </time>
        {comment.hidden && <span>非表示</span>}
      </div>
      <div className={comment.hidden ? styles.hiddenBody : undefined}>
        <Sentence>{comment.body}</Sentence>
      </div>
      {onHiddenChange && (
        <div className={styles.footer}>
          <Button
            text={comment.hidden ? '再表示する' : '非表示にする'}
            onClick={toggleHidden}
            disabled={submitting}
          />
          {failed && (
            <span role="alert" className={styles.error}>
              変更できませんでした。
            </span>
          )}
        </div>
      )}
    </article>
  )
}
