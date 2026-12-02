import "dotenv/config";
import { app } from "./http/app.js";
import { db } from "./shared/database/database.js";

const port = Number(process.env.PORT ?? 9002);
await db.connect();
app.listen(port, () => console.log(`Candidate service listening on http://localhost:${port}`));
