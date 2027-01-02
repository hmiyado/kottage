const styles = {
  container: ['flex flex-col space-y-0.5'].join(' '),
  label: ['text-caption text-text-muted'].join(' '),
  skeleton: [
    'animate-pulse motion-reduce:animate-none flex flex-col space-y-0.5',
  ].join(' '),
  body: ['h-4.0 w-full bg-surface-muted rounded'].join(' '),
  footer: ['h-1.0 w-10 bg-surface-muted rounded'].join(' '),
}

export default function CommentLoading({
  label,
}: {
  label: string
}): React.JSX.Element {
  return (
    <div role="status" className={styles.container}>
      <p className={styles.label}>{label}</p>
      <div className={styles.skeleton} aria-hidden="true">
        <div className={styles.body} />
        <div className={styles.footer} />
      </div>
    </div>
  )
}
