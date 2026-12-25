import React from 'react'
import ReactMarkdown from 'react-markdown'
import remarkBreaks from 'remark-breaks'
import rehypeHighlight from 'rehype-highlight'

export default function Sentence({
  title,
  children,
}: {
  title?: React.JSX.Element | string
  children: React.JSX.Element | string
}) {
  return (
    <>
      {title ? <h2 className="sentence-title">{title}</h2> : null}
      <section className="sentence-body">
        {typeof children === 'string' ? (
          <ReactMarkdown
            remarkPlugins={[remarkBreaks]}
            rehypePlugins={[rehypeHighlight]}
          >
            {children}
          </ReactMarkdown>
        ) : (
          children
        )}
      </section>
    </>
  )
}
