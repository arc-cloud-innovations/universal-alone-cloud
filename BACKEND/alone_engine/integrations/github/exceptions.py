class GitHubAuthError(Exception):
    """Base exception for GitHub Authorization Engine errors."""
    def __init__(self, message: str, status_code: int = 400):
        super().__init__(message)
        self.message = message
        self.status_code = status_code


class GitHubStateError(GitHubAuthError):
    """Raised when authorization state validation fails or expires."""
    pass


class GitHubSpoofingError(GitHubAuthError):
    """Raised when an installation identity mismatch or spoofing attempt is detected."""
    pass
