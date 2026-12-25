import React from 'react'

const baseStyle = [
  'inline-flex items-center justify-center min-h-[40px] px-1.0',
  'border-1 rounded-[6px] text-button font-semibold leading-none',
  'cursor-pointer disabled:cursor-not-allowed',
  'disabled:border-border disabled:text-text-disabled',
].join(' ')

const variantStyles = {
  primary: [
    'enabled:bg-accent enabled:border-accent enabled:text-on-accent',
    'enabled:hover:bg-accent-hover enabled:hover:border-accent-hover',
  ].join(' '),
  secondary: [
    'enabled:border-border-strong enabled:text-link',
    'enabled:hover:bg-surface-muted',
  ].join(' '),
  danger: [
    'enabled:border-danger enabled:text-danger',
    'enabled:hover:bg-surface-muted',
  ].join(' '),
}

export type ButtonVariant = keyof typeof variantStyles

export default function Button({
  text,
  variant = 'secondary',
  ...attributes
}: {
  text: string
  variant?: ButtonVariant
} & React.ButtonHTMLAttributes<HTMLButtonElement>) {
  return (
    <button
      type="button"
      className={`${baseStyle} ${variantStyles[variant]}`}
      {...attributes}
    >
      {text}
    </button>
  )
}
