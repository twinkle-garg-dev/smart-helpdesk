import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  // create-next-app turns on cacheComponents + partialPrefetching. They are off here on purpose (ADR-019):
  // every page of this app depends on the logged-in user's cookies, so there is nothing to prerender or share
  // between users, and with them on, every request-time read would need its own <Suspense> boundary.
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
};

export default nextConfig;
