import React, { useId } from 'react'

const styles = {
  label: ['block mb-0.25 text-button'].join(' '),
  textarea: [
    'block w-full min-h-10 px-[12px] py-[6px] resize-y',
    'bg-bg border-1 border-border-strong rounded-[6px]',
  ].join(' '),
}

export default function TextArea({
  label,
  ...attributes
}: {
  label: string
} & React.TextareaHTMLAttributes<HTMLTextAreaElement>) {
  const id = useId()
  return (
    <div>
      <label htmlFor={id} className={styles.label}>
        {label}
      </label>
      <textarea
        id={id}
        name={label}
        className={styles.textarea}
        {...attributes}
      />
    </div>
  )
}
