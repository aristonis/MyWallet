# Changelog

This file lists the changes in the latest release. Earlier releases, and the full notes for every
version, live in [`docs/releases/`](docs/releases/): one file per minor version (`v1_0.md`,
`v1_1.md`, ...), with each patch release grouped inside its minor version's file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/).

## [1.4.1] - 2026-12-04

Full notes: [docs/releases/v1_4.md](docs/releases/v1_4.md)

### Changed
- The Debts screen lists each person with only their net (green when they owe you, red when you
  owe them), and tapping a person opens a page with their debts, Lend, Borrow and Repayment.

### Fixed
- A person's entries now all show on their page; before, a currency line opened one debt's
  entries only, so a person with several debts seemed to have a single entry.

### Notes
- The database schema and backup format are unchanged from 1.4.0. Export a backup from Settings
  before updating.

[1.4.1]: https://github.com/aristonis/MyWallet/compare/v1.4.0...v1.4.1
