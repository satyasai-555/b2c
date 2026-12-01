import Header from "../../features/landing/LandingComponents/Header";

type InterviewHeaderProps = {
    onBack?: () => void;
    onRefer?: () => void;
};

/** Keep interview screens on the shared application header and auth menu. */
export default function InterviewHeader({ onRefer }: InterviewHeaderProps) {
    return <Header onAction={(title) => {
        if (title === "Refer & earn") onRefer?.();
    }} />;
}
