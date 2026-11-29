#!/usr/bin/env node
import { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { StdioServerTransport } from "@modelcontextprotocol/sdk/server/stdio.js";
import { matchCv, matchInput, searchInput, searchJobs } from "./tools.js";

const server = new McpServer({ name: "jobradar-mcp", version: "0.1.0" });
server.registerTool("search_jobs", {
  description: "Search public Vietnamese IT jobs by keyword, level, district and minimum salary in millions of VND. Supply lat, lng and radiusKm together for a nearby search. Pages start at zero. Returns total count, job ids and posting links.",
  inputSchema: searchInput,
}, searchJobs);
server.registerTool("match_cv", {
  description: "Rank jobs against the signed-in user's uploaded CV, optionally filtered by level and limit. Supply explainJobId instead to request AI feedback on one job, including skills gaps and suggested CV edits. Requires JOBRADAR_TOKEN.",
  inputSchema: matchInput,
}, matchCv);
await server.connect(new StdioServerTransport());
