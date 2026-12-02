# Relationship between jobs and reviews

> **How to view:** GitHub renders the Mermaid block below, and so does VS Code's Markdown preview. Nothing generates this file. Edit the diagram by hand, and keep it in step with `results.csv` and the customer key (`customer_id`, the phone number).

To export a PNG (needs Node.js; the first run downloads Chromium), run from the project root:

```
npx -p @mermaid-js/mermaid-cli mmdc -i docs/findings/relationship_diagram.md -o docs/findings/relationship.png
```

`mmdc` reads the Markdown and writes one PNG per Mermaid block, numbered: `docs/findings/relationship-1.png`.

`reviews.csv` and `jobs.csv` share no key. The link is the matcher's decision, recorded in `results.csv`, not a foreign key in the data.

```mermaid
erDiagram
    CUSTOMER ||--o{ JOB : "has (customer_id = phone)"
    JOB ||--o{ REVIEW_MATCH : "0..n reviews"
    REVIEW ||--o| REVIEW_MATCH : "0..1 job"

    CUSTOMER {
        string customer_id PK "phone"
        string customer_name
        string customer_email
    }
    JOB {
        string job_id PK
        string service_type
        string service_city
        string job_status
        datetime review_link_clicked_at
    }
    REVIEW {
        string review_id PK
        string author_name
        string rating
        datetime posted_at
    }
    REVIEW_MATCH {
        string review_id FK
        string job_id FK "blank when needs review or no match"
        string customer_id FK "phone, blank when no job"
        string confidence "high, medium, low, none"
        string reasons
    }
```

- **Reviews to jobs:** each review has at most one job. 31 of 40 reviews are matched, and 9 are not (5 need review, 4 have no match).
- **Jobs to reviews:** a job can have several reviews. The 31 matches cover 29 distinct jobs. J003 and J029 each have two reviews.
- **Customer:** there is no customer table. Job rows repeat customer details, and repeat customers share a phone number, which is the `customer_id` in `results.csv`. Reviews have no customer fields, so they connect only through the job.
