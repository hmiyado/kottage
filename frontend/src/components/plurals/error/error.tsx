import Sentence from '../../pieces/sentence/sentence'
import ContentRow from '../template/contentrow/contentrow'

const styles = {
  section: ['mb-[56px]'].join(' '),
}

export default function Error({
  title,
  description,
}: {
  title: string
  description: string
}) {
  return (
    <ContentRow>
      <section className={styles.section}>
        <Sentence title={title}>{description}</Sentence>
      </section>
    </ContentRow>
  )
}
