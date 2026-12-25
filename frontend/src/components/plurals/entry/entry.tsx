import Sentence from '../../pieces/sentence/sentence'
import { Entry as OpenApiEntry } from '../../../repository/openapi/generated'
import { dateFormatter, formatDisplayTime } from '../../../util/dateFormatter'
import Link from 'next/link'
import ContentRow from '../template/contentrow/contentrow'

const styles = {
  entry: ['mb-[56px]'].join(' '),
  titleLink: ['hover:underline'].join(' '),
  time: ['block'].join(' '),
  commentLink: ['underline hover:no-underline'].join(' '),
}

export type EntryProps = {
  serialNumber: number
  title: string
  body: string
  time: string
  author: string
  commentsCount: number
}

export function convertEntryToProps(openapiEntry: OpenApiEntry): EntryProps {
  const { dateTime } = openapiEntry
  return {
    serialNumber: openapiEntry.serialNumber,
    title: openapiEntry.title,
    body: openapiEntry.body,
    time: dateFormatter['YYYY-MM-DDThh:mm:ss+09:00'](dateTime),
    author: openapiEntry.author.screenName,
    commentsCount: openapiEntry.commentsTotalCount,
  }
}

export default function Entry({
  props,
  isLatest = false,
}: {
  props: EntryProps
  isLatest?: boolean
}) {
  const linkToEntry = `/entries/${props.serialNumber}`
  const meta = (
    <>
      <time dateTime={props.time} className={styles.time}>
        {formatDisplayTime(props.time)}
      </time>
      <Link href={linkToEntry} className={styles.commentLink}>
        {`comments: ${props.commentsCount}`}
      </Link>
    </>
  )
  const title = (
    <Link href={linkToEntry} className={styles.titleLink}>
      {isLatest ? <mark>{props.title}</mark> : props.title}
    </Link>
  )
  return (
    <article className={styles.entry}>
      <ContentRow meta={meta}>
        <Sentence title={title}>{props.body}</Sentence>
      </ContentRow>
    </article>
  )
}
