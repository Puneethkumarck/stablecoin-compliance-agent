# Jurisdictions are set where the rules actually differ, and they nest

A Jurisdiction is the territory at which stablecoin rules actually differ, not a country or bloc. Jurisdictions form a tree: in v1 that is EU, US (federal), and New York inside US. Choosing a Jurisdiction, whether in a Question or in a Profile, also brings in its Parent jurisdictions. A Comparison gives each nested Jurisdiction its own column, so federal and state rules never merge into one cell.

## Considered Options

- **One jurisdiction per country or bloc, filtered by regulator:** rejected. It is simpler, but GENIUS rules and NYDFS rules would share one cell even though they can conflict, and the UAE's four regulators cover separate territories.

## Consequences

Jurisdiction keys appear in archive paths, Profiles and Answer records, so they are hard to change later. The UAE tree (federal CBUAE rules, plus Dubai/VARA, ADGM and DIFC, and which federal rules apply inside the free zones) must be settled before the UAE is added. EU member states are not modelled as Jurisdictions for now.
