export const pageHead = (title: string, description: string) => () => ({
  meta: [{ title: `${title} · MusclesPro` }, { name: "description", content: description }],
});
