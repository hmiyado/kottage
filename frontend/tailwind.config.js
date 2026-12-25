export default {
  content: [
    './pages/**/*.{js,ts,jsx,tsx}',
    './components/**/*.{js,ts,jsx,tsx}',
  ],
  theme: {
    extend: {
      minHeight: {
        10: '10rem',
      },
    },
    spacing: {
      0.25: '0.25rem', // 4px
      0.5: '0.5rem',
      '1.0': '1.0rem', //16px
      1.5: '1.5rem',
      '2.0': '2.0rem',
      2.5: '2.5rem',
      '3.0': '3.0rem',
      '4.0': '4.0rem',
      4.5: '4.5rem',
      '8.0': '8.0rem',
      '9.0': '9.0rem',
      10: '10.0rem',
    },
    fontSize: {
      button: '0.875rem', // 14px
      caption: '0.8125rem', // 13px
    },
    borderWidth: {
      1: '1px',
    },
  },
}
