import { Constants } from '../../../../../util/constants'
import Button from '../../../../pieces/button/button'

const styles = {
  container: ['flex flex-col items-start gap-y-[14px]'].join(' '),
  label: ['text-caption text-text-muted'].join(' '),
  body: ['mb-0.5 break-all'].join(' '),
  link: ['underline hover:no-underline text-link'].join(' '),
}

export type SignOutFormProps = {
  screenName: string
  accountLinks: {
    service: string
    linking: boolean
  }[]
  onSignOutClicked: () => void
}

export default function SignOutForm({
  screenName,
  accountLinks,
  onSignOutClicked,
}: SignOutFormProps): React.JSX.Element {
  return (
    <div className={styles.container}>
      <dl>
        <dt className={styles.label}>名前</dt>
        <dd className={styles.body}>{screenName}</dd>
        <dt className={styles.label}>アカウント連携</dt>
        <dd className={styles.body}>
          {accountLinks.map(({ service, linking }) => {
            const linkStatus = linking ? (
              '連携中'
            ) : (
              <a
                className={styles.link}
                href={`${Constants.backendUrl}/oauth/google/authorize`}
              >
                連携する
              </a>
            )
            return (
              <div key={service}>
                {service}: {linkStatus}
              </div>
            )
          })}
        </dd>
      </dl>
      <Button text="ログアウト" onClick={onSignOutClicked}></Button>
    </div>
  )
}
