import Sentence from '../../pieces/sentence/sentence'
import ContentRow from '../template/contentrow/contentrow'

const styles = {
  sections: ['flex flex-col gap-y-2.5 mb-[56px]'].join(' '),
}

export default function Contact() {
  return (
    <ContentRow>
      <div className={styles.sections}>
        <section>
          <Sentence title="Skill">
            <>
              Android/Kotlin エンジニア。その他 Swift/iOS JavaScript,
              TypeScript, Ruby など。詳細は{' '}
              <a href="https://github.com/hmiyado/resume">GitHub レジュメ</a>{' '}
              を参照。
            </>
          </Sentence>
        </section>
        <section>
          <Sentence title="Price">時間単価6000円〜。詳細要相談。</Sentence>
        </section>
        <section>
          <Sentence title="Contact">
            <a href="https://twitter.com/miyado20th">Twitter</a>
          </Sentence>
        </section>
      </div>
    </ContentRow>
  )
}
