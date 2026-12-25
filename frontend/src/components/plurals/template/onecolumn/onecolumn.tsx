import React from 'react'
import Layout from '../layout/layout'

const styles = {
  main: [
    'flex-1 w-full max-w-[1088px] mx-auto',
    'px-[20px] column:px-2.0 pt-[20px] column:pt-[28px]',
  ].join(' '),
}

export default function OneColumn({ children }: { children: React.ReactNode }) {
  return (
    <Layout>
      <main className={styles.main}>{children}</main>
    </Layout>
  )
}
