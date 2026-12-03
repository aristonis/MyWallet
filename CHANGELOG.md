# Changelog

This file lists the changes in the latest release. Earlier releases, and the full notes for every
version, live in [`docs/releases/`](docs/releases/): one file per minor version (`v1_0.md`,
`v1_1.md`, ...), with each patch release grouped inside its minor version's file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/).

## [1.4.0] - 2026-12-04

Full notes: [docs/releases/v1_4.md](docs/releases/v1_4.md)

### Added
- Debts are grouped by person across currencies, with a per-currency overview, base-currency hints
  at the saved rate and a collapsible history on each card.
- Make default on Manage accounts chooses the account new entries and repayments start on.
- Tracking can save or share the period on screen as a PDF report (summary, categories, account
  balances at start and end, debts at the end), and Home offers last month's report in the first
  week of a month.

### Changed
- Privacy information and App license on About open the pages on aristonis.org in the browser; the
  offline pages remain the fallback when no browser is installed.

### Fixed
- One unreadable debt entry no longer blanks the Debts screen; only that person's history is hidden
  and the totals say a balance could not be checked.

### Notes
- The database schema and backup format are unchanged from 1.3.x. Export a backup from Settings
  before updating.

[1.4.0]: https://github.com/aristonis/MyWallet/compare/v1.3.1...v1.4.0
