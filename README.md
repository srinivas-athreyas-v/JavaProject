# JavaProject

Hospital appointment system backed by Supabase.

## Setup

1. Run `supabase/schema.sql` in the Supabase SQL editor.
2. Configure your environment variables by copying `.env.example` to `.env` (gitignored) and filling in your Supabase credentials, or set them directly in your shell:
   - `SUPABASE_URL` — project URL, e.g. `https://YOUR_PROJECT.supabase.co`
   - `SUPABASE_SERVICE_KEY` — `service_role` key (never commit it)
3. Compile and run from the project root:

```powershell
javac -encoding UTF-8 -d out/classes (Get-ChildItem -Recurse src\main\java -Filter *.java | ForEach-Object FullName)
java -cp out/classes com.hospital.web.HospitalServer --port 8080
```

The API and UI are then available at `http://localhost:8080`.
