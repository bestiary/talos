/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{js,ts,jsx,tsx}'],
  theme: {
    extend: {
      colors: {
        tac: {
          bg: '#1b1c1f',
          desktop: '#202226',
          panel: '#25272b',
          panel2: '#2e3136',
          hover: '#373a40',
          border: '#34373d',
          accent: '#d4d6dc',
          blue: '#6b8eb8',
          red: '#b86b6b',
          amber: '#b89c6b',
          green: '#6ea87e',
          text: '#e4e5e8',
          muted: '#9498a1',
        },
      },
    },
  },
  plugins: [],
};
