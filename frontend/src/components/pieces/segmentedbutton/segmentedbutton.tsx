import React from 'react'

const styles = {
  container: ['flex w-full'].join(' '),
  segment: [
    'relative flex flex-1 items-center justify-center min-h-[44px] px-1.0',
    'border-1 border-border-strong not-first:border-l-0',
    'first-of-type:rounded-l-[6px] last-of-type:rounded-r-[6px]',
    'text-button text-link cursor-pointer',
    'has-checked:bg-accent has-checked:text-on-accent',
    // 明るい表示では黄の面と背景の明暗の差が小さいため、太字と内枠でも示す
    'has-checked:font-bold has-checked:inset-ring-2 has-checked:inset-ring-on-accent',
    'has-focus-visible:z-10 has-focus-visible:outline-2',
    'has-focus-visible:outline-offset-2 has-focus-visible:outline-focus',
  ].join(' '),
  // display: none にするとキーボードで選べなくなるため、透明にして重ねる
  input: ['absolute inset-0 w-full h-full opacity-0 cursor-pointer'].join(' '),
}

export interface Segment {
  label: string
  id: string
}

export type SegmentedButtonProps<T extends Segment> = {
  name: string
  label: string
  segments: T[]
  defaultSegmentId?: T['id']
  onSelectedSegment: (segment: T) => void
}

export default function SegmentedButton<T extends Segment>({
  name,
  label,
  segments,
  defaultSegmentId,
  onSelectedSegment,
}: SegmentedButtonProps<T>): React.JSX.Element {
  return (
    <fieldset className={styles.container} aria-label={label}>
      {segments.map((segment) => {
        return (
          <label key={segment.id} className={styles.segment}>
            <input
              type="radio"
              name={name}
              className={styles.input}
              defaultChecked={segment.id === defaultSegmentId}
              onChange={() => onSelectedSegment(segment)}
            />
            {segment.label}
          </label>
        )
      })}
    </fieldset>
  )
}
