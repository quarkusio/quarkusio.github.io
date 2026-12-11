# Quarkus Insights #271: Garbage In, Insight Out: Document Intelligence for AI-Infused Java Apps

This summary was generated using AI, reviewed by humans - [watch the video](https://youtube.com/live/DmYtBfNrA8E) for the full story.

## Quarkus Insights #271: Garbage In, Insight Out: Document Intelligence for AI-Infused Java Apps

An AI application is only as good as the data you feed it, and most real-world data lives in documents that were never designed to be read by machines. In episode 271, host Holly Cummins is joined by regular host Eric Deandrea, who swaps the host chair for the guest chair. Eric walks through a live demo that asks the same questions of the same research paper using three different ingestion strategies, and shows how much the quality of extraction and chunking changes the answers you get back.

[Repo for the Application](https://github.com/edeandrea/garbage-in-insight-out) | [Presentation Slides](https://speakerdeck.com/edeandrea/12-7-26-quarkus-insights-garbage-in-insight-out)

<iframe width="560" height="315" src="https://www.youtube.com/embed/DmYtBfNrA8E" title="YouTube video player" frameborder="0" allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share" referrerpolicy="strict-origin-when-cross-origin" allowfullscreen></iframe>

## Quarkus News

Holly reminded everyone that the Quarkus:Dev call for papers closed the previous week, and said the team is looking forward to sharing the program in February. After the excitement of the Quarkus 4 release, the ecosystem is now rolling out updates. Eric had been filing bugs and fixes against the Quarkus update recipes while testing upgrades of the Quarkus Superheroes sample, hoping to do the hard work so that others do not have to.

## Why Document Intelligence Matters

Eric said that retrieval-augmented generation (RAG) feels like last year's topic, but he uses it here only as a use case. The same techniques apply any time you need to look inside documents and extract information, whether you feed the result to an LLM, or use it for semantic, vector, or graph-based search. A typical example is a human resources team with piles of PowerPoint and PDF files on [SharePoint](https://www.microsoft.com/microsoft-365/sharepoint/collaboration) or OneDrive that employees want to query in a self-service way, such as asking about the vacation policy.

A RAG pipeline has two halves. Ingestion splits documents into chunks, computes embeddings, and stores them in an embedding store. Retrieval finds the relevant chunks when a user asks a question and passes them to the model. This episode focuses on ingestion. In the demo it runs at application startup, but in production it would normally be a separate data processing pipeline.

The test document is a 2022 research paper in ACM format about document layout analysis, which makes it pleasantly meta. It has two columns, embedded figures, tables, charts, and references, so it is a hard case for any extractor. A PDF is built to look the same everywhere for a human reader, not to be understood by a program, so correlating a heading with the text beneath it is far from trivial.

## The Demo Setup

The demo application is open source and has a web UI built with [Vaadin](https://vaadin.com/), which Eric likes because it feels natural to someone with a Swing background. It uses [LangChain4j](https://github.com/langchain4j/langchain4j) through the Quarkus LangChain4j extension, stores embeddings in [pgvector](https://github.com/pgvector/pgvector), and retrieves the top four chunks for each question. Everything runs locally with [Ollama](https://ollama.com/) and the 30 billion parameter [Qwen3](https://qwenlm.github.io/blog/qwen3/) model, so there are no external calls and no frontier model costs. A smaller model failed just as badly, so the results are consistent.

Eric made a point of keeping everything constant except one variable at a time. The retrieval side never changes. Each strategy gets its own table in one database, populated in parallel at startup, and the UI lets you ask the same question of all three at once and inspect the chunks behind each answer.

## Mode A: The Naive Approach

The first strategy is the one many people reach for. It uses the [Apache Tika](https://tika.apache.org/) document parser that ships with LangChain4j, splits the text by sentence with some token overlap, and adds extra metadata holding the two sentences before and after each chunk.

Asked "who wrote the paper?", it confidently named the wrong people, none of whom were from IBM. The paper actually has five IBM authors, listed prominently at the top and again in the ACM reference format section. Tika instead pulled the fifth bullet from the references list, which scored highest after chunking. Tika is a general-purpose parser, and it cannot attribute content to pages, tables, or figures, so there is no provenance to check the answer against. It also cannot understand tables or images.

Holly and Eric noted that this failure is not just a demo curiosity. A published paper on electron microscopy was once scraped by machines that read across columns, joined unrelated text, and produced a famously nonsensical phrase that spread across the internet.

## Why a Bigger Model Is Not the Answer

Eric covered the usual objections to simply throwing resources at the problem:

- **Vision models:** Reading charts and tables with a vision language model costs more tokens and money, and large vision models are slow, which is tolerable in a demo but not in a production pipeline.
- **Bigger context:** Handing the whole document to a larger model only moves the chunking problem down the line. More data does not mean better results, much like giving a model too many MCP servers confuses it.
- **Data sovereignty:** Some organizations cannot send documents to an online model at all, so running on premises with a small model matters.

## Mode B: Docling with the Same Chunking

[Docling](https://docling.ai/) is an open source document intelligence project that started in [IBM Research](https://research.ibm.com/). It handles multiple input formats and produces markdown, HTML, or a lossless JSON representation that records the relationships between elements, so you can trace data back to a page, table, figure, or caption. Support is available through [watsonx](https://www.ibm.com/products/watsonx), but the project itself is fully open source.

The catch for Java developers is that Docling lives in the Python ecosystem. The Java integration talks to a container image that exposes a REST API. Eric maintains [Docling Java](https://github.com/docling-project/docling-java), a framework-agnostic library that lives in the Docling project and is versioned with it, together with Thomas Vitali. On top of it sits the [Quarkus Docling extension](https://github.com/quarkiverse/quarkus-docling), which Eric co-maintains with Alex Soto and which adds Dev Services and a Dev UI card that embeds the Docling UI and its Swagger API. Thomas owns the [Arconia](https://arconia.io/) side, which brings Docling to Spring Boot, and the two joined forces after Eric saw a LinkedIn post describing the same problems he was having.

In Mode B, the only change is swapping Tika for the Docling parser from LangChain4j, called through its async API so that HTTP connections are not held open while Docling works. Chunking stayed identical. The retrieved chunks changed, but the model still got the answer wrong, and with more confidence than before. Extraction alone was not enough.

## Mode C: Hybrid Chunking and Provenance

In Mode C, the document goes to Docling and Docling does the chunking too, using its understanding of document structure. The same question now returned the right authors, pulled from the ACM reference format on page eight and flagged as a list item. The answer also came back much faster, since the relationships were resolved at ingestion time. That is the Quarkus trade of paying up front for speed at runtime.

Ingestion times, with Docling, the model, and everything else sharing one laptop, were roughly:

- **Mode A (Tika):** about 2 seconds.
- **Mode B (Docling, naive chunking):** about 40 seconds.
- **Mode C (Docling, hybrid chunking):** about 45 seconds.

Because provenance is stored in the vector store metadata, you could skip the LLM entirely and still get the page, element type, and reference for every hit.

## Putting the Three Modes to the Test

Eric ran a series of questions against all three modes:

- **Number of annotators:** All three got it right, but they got there differently, with Mode C citing the annotation campaign section on page five.
- **Percentage of patents:** The figure shows 8 percent. Mode A and Mode B read the answer from text summarizing the figure. Mode C read it from the picture itself, identified as Figure 2 on page three, but then answered 21 percent, which is wrong. The demo's slide predicted a different result, because Docling had changed since it was written. Sometimes the more sophisticated approach is not better.
- **Best network architecture:** All three chose YOLO v5x from Table 2, with Mode A reasoning from the extended content, Mode B using the table caption, and Mode C reading the table data directly.
- **Margin of victory:** This needed both reading the table and doing arithmetic. When Eric prepared the slides only Mode C could do it, but in the live run all three gave up, with Mode C having the data but failing the math.

The mixed results led to the main point. Updating Docling by one version changed the results, so you need a way to evaluate your pipeline before production. Eric has a talk on exactly that topic.

## Docling and LangChain4j Integration

In response to Holly's question about how tight the integration is, Eric explained that LangChain4j does not mirror the whole Docling API, because that would mean chasing every change. Instead, you can pass a custom request to the document parser and supply a lambda to process the response however you like, or rely on the default, which returns text segments. Enhancements are on the way that make the call a simple method invocation. A threading bug in dev mode, caused by class loading when work moves between threads, is already fixed upstream and will arrive in the next LangChain4j release. Hybrid chunking currently goes through the Quarkus Docling extension and the Docling API directly, and a pending LangChain4j pull request should make this easier. Eric also noted that he had to write some code to follow the references inside Docling's JSON output.

Holly mentioned that there is also a Quarkus Tika extension, but Eric said it is overkill for this case, since LangChain4j brings in everything the Tika parser needs.

## Key Takeaways

1. **Extraction quality drives answer quality:** A generic parser can retrieve a plausible but wrong chunk with high confidence, and no model upgrade will fix a bad chunk.
2. **Small local models are enough:** With good ingestion, a self-hosted model can produce good answers without frontier model costs or sending documents off site.
3. **Provenance builds trust:** Knowing the page, element, and reference behind an answer lets you verify it, and Tika cannot provide it.
4. **Change one variable at a time:** Comparing extraction and chunking separately shows where quality really comes from.
5. **Pay at ingestion, save at query time:** Docling hybrid chunking costs more upfront but speeds up retrieval.
6. **More advanced is not always better:** Results shifted between modes and between Docling versions, so test and evaluate before production.
7. **Java developers have options:** Docling Java is framework-agnostic, the Quarkus extension adds dev mode and a Dev UI, and Arconia serves Spring Boot users.

## Conclusion

Document intelligence is less about the model and more about what you give it. Eric's demo shows that structure-aware extraction and chunking, with provenance preserved, make small local models far more useful, while also reminding us that results move with every version and must be measured. Next week is the last Quarkus Insights before the winter break, when Tom Cools will show how Timefold plans Santa's Christmas delivery route.

###### Watch the full episode on the [Quarkus YouTube channel](https://www.youtube.com/quarkusio).
