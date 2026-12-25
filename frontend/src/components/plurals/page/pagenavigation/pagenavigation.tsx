import Link from 'next/link'

const itemStyle =
  'inline-flex items-center justify-center min-w-[40px] min-h-[40px] px-0.5'

const styles = {
  container: ['flex flex-wrap gap-x-0.5 gap-y-0.25 text-button'].join(' '),
  currentPage: [
    itemStyle,
    'rounded-[6px] bg-accent text-on-accent font-bold',
  ].join(' '),
  link: [itemStyle, 'underline hover:no-underline text-link'].join(' '),
  disabledLink: [itemStyle, 'text-text-disabled'].join(' '),
}

function PageLink({
  href,
  text,
  enabled,
}: {
  href: string
  text: string
  enabled?: boolean
}) {
  if (enabled) {
    return (
      <Link href={href} className={styles.link}>
        {text}
      </Link>
    )
  } else {
    return <span className={styles.disabledLink}>{text}</span>
  }
}

export default function PageNavigation({
  totalPages,
  currentPage,
}: {
  totalPages: number
  currentPage: number
}): React.JSX.Element {
  const enableNext = currentPage < totalPages
  const enablePrevious = currentPage > 1
  return (
    <nav className={styles.container} aria-label="ページ送り">
      <PageLink href={'/pages/1'} text="最新" enabled={enablePrevious} />
      <PageLink
        href={`/pages/${currentPage - 1}`}
        text="前へ"
        enabled={enablePrevious}
      />
      <span className={styles.currentPage} aria-current="page">
        {currentPage}
      </span>
      <PageLink
        href={`/pages/${currentPage + 1}`}
        text="次へ"
        enabled={enableNext}
      />
      <PageLink
        href={`/pages/${totalPages}`}
        text="最後"
        enabled={enableNext}
      />
    </nav>
  )
}
