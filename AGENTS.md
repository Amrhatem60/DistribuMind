# Development Guidelines

## Code Quality
- Write clean, modular, maintainable code.
- Follow existing project conventions.
- Reuse components and utilities.
- Avoid overengineering and unnecessary dependencies.
- Preserve existing functionality.
- Handle errors and edge cases.
- Never expose secrets.

## UI/UX Design
- Create premium, polished, production-ready interfaces.
- Avoid generic AI-generated design patterns.
- Use strong typography and clear visual hierarchy.
- Maintain consistent spacing and design tokens.
- Avoid excessive gradients, shadows and rounded cards.
- Use meaningful, subtle animations.
- Ensure responsive layouts on all screen sizes.
- Include loading, empty, error and success states.
- Ensure accessibility and keyboard navigation.
- Use high-quality icons and relevant visual assets.
- Preserve the existing design system.
- Verify visual quality in the browser when available.

## Token Efficiency
- Inspect only files relevant to the current task.
- Avoid scanning the entire repository unnecessarily.
- Make focused changes instead of rewriting files.
- Do not repeat previous explanations.
- Avoid unnecessary tool calls and subagents.
- Run relevant tests and checks.
- Keep final summaries concise.
- Ask questions only when genuinely blocked.


## Project Documentation & Business Requirements

- Treat the `docs/` directory as the primary source of truth for approved project requirements.
- Study the project documentation before implementing or modifying business functionality.
- Understand the project objectives, PRD, business rules, architecture, ERD, UML diagrams, workflows, database relationships, API contracts, and RBAC requirements.
- Ensure every implementation aligns with the documented requirements.
- Consult relevant diagrams and embedded PDF documentation, not only Markdown filenames or summaries.
- Distinguish approved requirements from proposed or pending decisions.
- If the implementation conflicts with approved documentation, investigate and correct the implementation.
- Do not invent undocumented business rules or financial formulas.
- Record genuine ambiguities and propose solutions for owner approval.
- Reuse previously established project understanding instead of repeatedly scanning the same documentation.
- Token efficiency must never compromise correctness, security, or requirements coverage.

## Project Continuity & Safety

- Read the latest handover and implementation progress before resuming previous work.
- Preserve existing source files and uncommitted user changes.
- Never perform destructive Git or database operations without explicit approval.
- Use disposable databases for integration testing.
- Verify functionality before marking tasks complete.
- Maintain accurate implementation progress and verification records.
- Keep generated build artifacts separate from source code.
- Never report skipped or unexecuted tests as successful.