const styles = {
  container: ['flex flex-col space-y-0.5'].join(' '),
  label: ['text-caption text-text-muted'].join(' '),
  skeleton: [
    'animate-pulse motion-reduce:animate-none flex flex-col space-y-0.5',
  ].join(' '),
  content: ['bg-surface-muted h-2.5 rounded'].join(' '),
}

// ログイン、新規登録、ログアウトの応答を待つ間に出る
export default function UserFormLoading(): React.JSX.Element {
  return (
    <div role="status" className={styles.container}>
      <p className={styles.label}>処理中</p>
      <div className={styles.skeleton} aria-hidden="true">
        <div className={styles.content}></div>
        <div className={styles.content}></div>
      </div>
    </div>
  )
}
