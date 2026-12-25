import Avatar from '../../pieces/avatar/avatar'
import Button from '../../pieces/button/button'
import ErrorBoundary from '../errorboundary/errorboundary'
import { Suspense, useContext, useEffect, useRef, useState } from 'react'
import UserContext from '../../../context/user'
import UserForm from './userform/userform'
import UserFormLoading from './userform/userformloading/userformloading'

const styles = {
  avatar: [
    'avatar-button',
    'absolute z-20 rounded-full cursor-pointer',
    'right-[12px] top-0.5 w-[56px] h-[56px]',
    'wide:right-1.5 wide:top-[20px] wide:w-[176px] wide:h-[176px]',
  ].join(' '),
  panel: [
    'account-panel',
    'absolute z-10 w-[320px] max-w-[calc(100%-24px)] p-1.0',
    'right-[12px] top-4.5 wide:right-1.5 wide:top-[208px]',
    'bg-bg text-text border-1 border-border-strong rounded-[6px]',
  ].join(' '),
}

const panelId = 'account-panel'

export default function Account(): React.JSX.Element {
  const { user } = useContext(UserContext)
  const [open, setOpen] = useState(false)
  const containerRef = useRef<HTMLDivElement>(null)
  const avatarRef = useRef<HTMLButtonElement>(null)

  useEffect(() => {
    if (!open) {
      return
    }
    const closeByEscape = (e: KeyboardEvent) => {
      // 日本語入力の変換を取り消す Esc では閉じない
      if (e.key !== 'Escape' || e.isComposing) {
        return
      }
      setOpen(false)
      avatarRef.current?.focus()
    }
    const closeByOutsidePointer = (e: PointerEvent) => {
      if (!containerRef.current?.contains(e.target as Node)) {
        setOpen(false)
      }
    }
    document.addEventListener('keydown', closeByEscape)
    document.addEventListener('pointerdown', closeByOutsidePointer)
    return () => {
      document.removeEventListener('keydown', closeByEscape)
      document.removeEventListener('pointerdown', closeByOutsidePointer)
    }
  }, [open])

  const handleErrorBoundaryFallback = (
    _error: Error,
    resetError: () => void,
  ) => {
    return (
      <div>
        <p>エラーが発生しました。</p>
        <Button text="戻る" onClick={resetError}></Button>
      </div>
    )
  }

  return (
    <div ref={containerRef}>
      <button
        ref={avatarRef}
        type="button"
        className={styles.avatar}
        aria-label={user ? 'アカウント' : 'ログインフォーム'}
        aria-expanded={open}
        aria-controls={open ? panelId : undefined}
        onClick={() => setOpen((pre) => !pre)}
      >
        <Avatar />
      </button>
      {open ? (
        <div id={panelId} className={styles.panel}>
          <ErrorBoundary fallback={handleErrorBoundaryFallback}>
            <Suspense fallback={<UserFormLoading />}>
              <UserForm />
            </Suspense>
          </ErrorBoundary>
        </div>
      ) : null}
    </div>
  )
}
