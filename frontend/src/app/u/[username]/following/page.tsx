"use client";

import { use } from "react";
import { AuthorRelationsList } from "@/components/AuthorRelationsList";
import { useAuth } from "@/lib/auth-store";

export default function AuthorFollowingPage({
  params,
}: {
  params: Promise<{ username: string }>;
}) {
  const { username: rawUsername } = use(params);
  const username = decodeURIComponent(rawUsername);
  const { token } = useAuth();
  return (
    <AuthorRelationsList
      key={`following:${username}:${token ?? "guest"}`}
      username={username}
      mode="following"
      token={token}
    />
  );
}
