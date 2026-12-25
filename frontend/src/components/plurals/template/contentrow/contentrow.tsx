import React from 'react'

const styles = {
  row: [
    'column:grid column:grid-cols-[152px_minmax(0,640px)] column:gap-x-1.5',
  ].join(' '),
  meta: [
    'flex flex-wrap gap-x-[12px] column:block column:pt-0.5',
    'text-caption leading-[1.7] text-text-muted',
  ].join(' '),
  content: ['min-w-0 max-w-[640px] column:col-start-2'].join(' '),
}

/** 左に日付などの補足、右に本文を置く行。狭い画面では補足を本文の上に置く */
export default function ContentRow({
  meta,
  children,
}: {
  meta?: React.ReactNode
  children: React.ReactNode
}): React.JSX.Element {
  return (
    <div className={styles.row}>
      {meta ? <div className={styles.meta}>{meta}</div> : null}
      <div className={styles.content}>{children}</div>
    </div>
  )
}
