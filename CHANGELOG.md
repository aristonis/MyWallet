# Changelog

This file lists the changes in the latest release. Earlier releases, and the full notes for every
version, live in [`docs/releases/`](docs/releases/): one file per minor version (`v1_0.md`,
`v1_1.md`, ...), with each patch release grouped inside its minor version's file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/).

## [1.3.1] - 2026-12-03

Full notes: [docs/releases/v1_3.md](docs/releases/v1_3.md)

### Changed
- Add transaction floats over the list on Home, Transactions and account pages. The Transactions
  date range and type filters scroll away with the entries, and Edit account moves to the top bar
  of the account page.

### Fixed
- The Add transaction button no longer hides the last entries of a list on small screens or in
  landscape.
- A repayment between two currencies whose interest part was lost now shows as unreadable instead
  of leaving its interest out of Tracking.

### Notes
- The database schema and backup format are unchanged from 1.3.0. Export a backup from Settings
  before updating.

[1.3.1]: https://github.com/aristonis/MyWallet/compare/v1.3.0...v1.3.1
