import React, { useId } from 'react'

const styles = {
  label: ['block mb-0.25 text-button'].join(' '),
  input: [
    'block w-full px-[12px] py-[6px]',
    'bg-bg border-1 border-border-strong rounded-[6px]',
  ].join(' '),
}

export default function TextField({
  label,
  ...attributes
}: {
  label: string
} & React.InputHTMLAttributes<HTMLInputElement>) {
  const id = useId()
  const { type = 'text' } = attributes
  const realType = ['text', 'password', 'number', 'email'].includes(type)
    ? type
    : 'text'
  return (
    <div>
      <label htmlFor={id} className={styles.label}>
        {label}
      </label>
      <input
        id={id}
        name={label}
        className={styles.input}
        {...attributes}
        type={realType}
      />
    </div>
  )
}
