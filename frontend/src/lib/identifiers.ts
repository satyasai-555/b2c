// Match Java's canonical lower-case ObjectId contract. IDs remain opaque strings.
export const isObjectId = (value: unknown): value is string =>
    typeof value === "string" && value.length === 24 && /^[0-9a-f]{24}$/.test(value);

// Answer tokens are UUIDs, not MongoDB identifiers.
export const isUuid = (value: unknown): value is string =>
    typeof value === "string" && value.length === 36 && /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(value);
