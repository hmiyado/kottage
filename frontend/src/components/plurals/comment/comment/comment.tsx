import { Comment as OpenApiComment } from '../../../../repository/openapi/generated'
import Sentence from '../../../pieces/sentence/sentence'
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
}

export interface CommentProps {
  name: string
  body: string
  createdAt: string
}

export function convertCommentToProps(
  openapiComment: OpenApiComment,
): CommentProps {
  const { createdAt } = openapiComment
  return {
    name: openapiComment.name,
    body: openapiComment.body,
    createdAt: dateFormatter['YYYY-MM-DDThh:mm:ss+09:00'](createdAt),
  }
}

export default function Comment({
  comment,
}: {
  comment: CommentProps
}): React.JSX.Element {
  return (
    <article className={styles.comment}>
      <div className={styles.meta}>
        <span className={styles.name}>{comment.name}</span>
        <time dateTime={comment.createdAt}>
          {formatDisplayTime(comment.createdAt)}
        </time>
      </div>
      <Sentence>{comment.body}</Sentence>
    </article>
  )
}
