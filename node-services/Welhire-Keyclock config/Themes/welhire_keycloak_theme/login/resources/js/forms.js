document.addEventListener("DOMContentLoaded", () => {
    const toggles = document.querySelectorAll("[data-toggle-target]");

    toggles.forEach((btn) => {
        const targetId = btn.getAttribute("data-toggle-target");
        const input = document.getElementById(targetId);
        if (!input) return;

        btn.addEventListener("click", () => {
            const isPassword = input.type === "password";
            input.type = isPassword ? "text" : "password";
            btn.setAttribute("aria-label", isPassword ? "Hide value" : "Show value");
        });
    });

    document.querySelectorAll(".otp-input").forEach((input) => {
        input.addEventListener("input", () => {
            input.value = input.value.replace(/[^0-9]/g, "").slice(0, input.maxLength || 6);
        });
    });
});
