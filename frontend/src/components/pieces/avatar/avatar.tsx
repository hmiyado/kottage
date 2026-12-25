import React from 'react'

const styles = {
  icon: ['block w-full h-full rounded-full'].join(' '),
}

export default function Avatar(): React.JSX.Element {
  return (
    // oxlint-disable-next-line nextjs/no-img-element
    <img
      src="/components/pieces/avatar/miyado_icon.svg"
      alt=""
      className={styles.icon}
    />
  )
}
