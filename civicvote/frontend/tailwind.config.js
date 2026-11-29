/** Professional palette: midnight navy (ink) + indigo primary + emerald success + amber warning. */
export default {
  content: ["./index.html", "./src/**/*.{js,jsx}"],
  darkMode: "class",
  theme: {
    extend: {
      fontFamily: { sans: ['"Inter Variable"', "Inter", "system-ui", "-apple-system", "Segoe UI", "sans-serif"] },
      colors: {
        ink: { 950: "#050816", 900: "#0b1020", 800: "#111831", 700: "#1a2342", 600: "#25305a" },
        brand: {
          50: "#eef2ff", 100: "#e0e7ff", 200: "#c7d2fe", 300: "#a5b4fc", 400: "#818cf8",
          500: "#6366f1", 600: "#4f46e5", 700: "#4338ca", 800: "#3730a3", 900: "#312e81",
        },
      },
      boxShadow: {
        glow: "0 0 0 1px rgba(99,102,241,.25), 0 10px 40px -10px rgba(79,70,229,.55)",
        card: "0 1px 2px rgba(16,24,40,.04), 0 4px 16px -4px rgba(16,24,40,.08)",
      },
      backgroundImage: {
        grid: "linear-gradient(rgba(255,255,255,.05) 1px, transparent 1px), linear-gradient(90deg, rgba(255,255,255,.05) 1px, transparent 1px)",
      },
      keyframes: {
        shimmer: { "0%": { backgroundPosition: "200% 0" }, "100%": { backgroundPosition: "-200% 0" } },
        dash: { to: { strokeDashoffset: "-24" } },
      },
      animation: { shimmer: "shimmer 1.4s linear infinite", dash: "dash 1s linear infinite" },
    },
  },
  plugins: [],
};
