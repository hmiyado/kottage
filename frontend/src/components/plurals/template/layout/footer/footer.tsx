import { Constants } from '../../../../../util/constants'
import ContentRow from '../../contentrow/contentrow'

const styles = {
  footer: ['band'].join(' '),
  container: ['w-full max-w-[1088px] mx-auto px-[20px] column:px-2.0'].join(
    ' ',
  ),
  bar: [
    'flex flex-wrap items-center content-center gap-x-[20px]',
    'min-h-[4.5rem] text-button',
  ].join(' '),
  link: [
    'inline-flex items-center justify-center min-w-[44px] min-h-[44px]',
    'hover:underline',
  ].join(' '),
}

const services = [
  { name: 'GitHub', url: 'https://github.com/hmiyado' },
  { name: 'Qiita', url: 'https://qiita.com/hmiyado' },
  { name: 'Twitter', url: 'https://twitter.com/miyado20th' },
]

export default function Footer() {
  return (
    <footer className={styles.footer}>
      <div className={styles.container}>
        <ContentRow>
          <div className={styles.bar}>
            <span>{Constants.copyright}</span>
            {services.map(({ name, url }) => (
              <a
                key={name}
                href={url}
                target="_blank"
                rel="noreferrer"
                className={styles.link}
              >
                {name}
              </a>
            ))}
          </div>
        </ContentRow>
      </div>
    </footer>
  )
}
