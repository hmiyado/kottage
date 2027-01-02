# Frontend

Guidance for coding agents working in `frontend/`. See `../AGENTS.md` for repository-wide rules.

## Project Overview

This is the frontend for "kottage" - a Japanese blog platform built with Next.js, React, and TypeScript. The application uses a component-based architecture with a clear separation between pieces (atomic components), plurals (composite components), and presentation layers.

## Development Commands

### Setup

```bash
pnpm install
```

### Development

```bash
pnpm dev         # Run development server with TypeScript watching
pnpm dev:noTs    # Run development server without TypeScript checking
pnpm ts          # Run TypeScript type checking
pnpm ts --watch  # Run TypeScript type checking in watch mode
```

### Testing

```bash
pnpm test        # Run Vitest tests
```

### Building

```bash
pnpm build       # Build for production
pnpm start       # Start production server
```

### Linting

```bash
pnpm lint        # Run Oxlint
```

### API Client Generation

```bash
pnpm generate-client    # Generate OpenAPI client from spec
pnpm regenerate-client  # Remove and regenerate OpenAPI client
```

### Component Generation

```bash
pnpm create-component   # Generate new component using Hygen templates
```

## Architecture

### Component Structure

The codebase follows a hierarchical component architecture:

- **pieces/**: Atomic components (buttons, text fields, avatars)
- **plurals/**: Composite components that combine pieces (forms, lists, menus)
- **presentation/**: High-level page components
- **plurals/template/**: Layout components (headers, footers, column layouts)

### Key Technologies

- **Next.js**: React framework with Pages Router (`src/pages/`)
- **React**: UI library with Suspense and concurrent features
- **TypeScript**: Type safety with strict configuration (native `tsc` CLI)
- **Tailwind CSS**: Utility-first CSS framework with custom design tokens
- **Vitest**: Testing framework with jsdom environment
- **SWR**: Data fetching with suspense support
- **MSW**: Mock Service Worker for API mocking

### State Management

- **UserContext**: Global user state management via React Context
- **SWR**: Server state management with automatic revalidation

### API Integration

- **OpenAPI Generated Client**: Auto-generated TypeScript client from backend spec
- **KottageClient**: Singleton API client with CSRF protection middleware

### Configuration Files

- **tsconfig.json**: TypeScript configuration (switches between dev/production; `pnpm ts` targets `tsconfig.dev.json` directly)
- **next.config.js**: Next.js configuration with i18n (Japanese locale) and `experimental.useTypeScriptCli`
- **DESIGN.md**: Design rules, and how and why the look differs from the shared standard
- **design-tokens.json**: Values changed from or added to the standard, with their CSS variable names
- **src/pages/globals.css**: Design tokens (light values in `:root`, dark overrides in `prefers-color-scheme: dark`), registered as Tailwind colors and fonts via `@theme inline`
- **tailwind.config.js**: Custom spacing and font size scales
- **vitest.config.mts**: Test configuration with React and native Vite `resolve.tsconfigPaths`
- **.oxlintrc.json**: Oxlint configuration (nextjs/react/import/jsx-a11y/typescript rules)

### Testing Strategy

- **Unit Tests**: Components tested with React Testing Library
- **Setup**: Global test configuration in `src/test/setupTests.tsx`
