import Link from 'next/link'
import { Constants } from '../../../../../util/constants'
import Account from '../../../account/account'
import ContentRow from '../../contentrow/contentrow'

const styles = {
  header: ['band'].join(' '),
  container: [
    'relative w-full max-w-[1088px] mx-auto px-[20px] column:px-2.0',
  ].join(' '),
  // 狭い画面では、右端のアバターの分を空ける
  bar: [
    'flex items-center column:justify-between gap-x-[8px] min-[375px]:gap-x-[20px]',
    'h-4.5 mr-4.5 column:mr-0',
  ].join(' '),
  title: ['text-[1.125rem] font-bold'].join(' '),
  nav: ['flex gap-x-[8px] min-[375px]:gap-x-[20px] text-button'].join(' '),
  link: [
    'inline-flex items-center justify-center min-w-[44px] min-h-[44px]',
    'hover:underline',
  ].join(' '),
}

export default function Header() {
  return (
    <header className={styles.header}>
      <div className={styles.container}>
        <ContentRow>
          <div className={styles.bar}>
            <h1 className={styles.title}>
              <Link href={'/'} className={styles.link}>
                {Constants.title}
              </Link>
            </h1>
            <nav className={styles.nav} aria-label="サイト内">
              <Link href="/contact" className={styles.link}>
                Contact
              </Link>
              <a
                href={Constants.atomFilePath}
                target="_blank"
                rel="noreferrer"
                className={styles.link}
              >
                Feed
              </a>
            </nav>
          </div>
        </ContentRow>
        <Account />
      </div>
    </header>
  )
}
