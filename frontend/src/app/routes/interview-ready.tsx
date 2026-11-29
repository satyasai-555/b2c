import InterviewReadyPage from "../../features/interview/InterviewReadyPage";


export function meta() {
  return [
    { title: "Get Ready | WelHire" },
    {
      name: "description",
      content: "Test your microphone and camera before starting your interview.",
    },
  ];
}

export default function InterviewReadyRoute() {
  return <InterviewReadyPage />;
}
