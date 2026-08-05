import re
import unicodedata
from datetime import datetime
from ..repositories.profile_repository import ProfileRepository

NAME_MIN_LENGTH = 2
NAME_MAX_LENGTH = 50
VALID_NAME_CHARS = set(" .'-")


def is_unicode_letter(character: str) -> bool:
    return unicodedata.category(character).startswith("L")


class ProfileService:
    def __init__(self):
        self.profile_repository = ProfileRepository()

    def get_profile(self):
        return self.profile_repository.get_profile()

    def is_setup_completed(self) -> bool:
        profile = self.get_profile()
        return bool(profile and profile.setup_completed)

    def normalize_name(self, name: str) -> str:
        return " ".join(name.strip().split())

    def validate_name(self, name: str) -> str:
        normalized = self.normalize_name(name)
        if len(normalized) < NAME_MIN_LENGTH or len(normalized) > NAME_MAX_LENGTH:
            raise ValueError(
                "Please enter a valid name using letters, spaces, dots, apostrophes, or hyphens."
            )
        for char in normalized:
            if char in VALID_NAME_CHARS:
                continue
            if is_unicode_letter(char):
                continue
            raise ValueError(
                "Please enter a valid name using letters, spaces, dots, apostrophes, or hyphens."
            )
        return normalized

    def get_first_name(self, person_name: str) -> str:
        if not person_name:
            return ""
        return person_name.strip().split()[0]

    def get_greeting(self, person_name: str) -> str:
        hour = datetime.now().hour
        if hour < 12:
            prefix = "Good morning"
        elif hour < 17:
            prefix = "Good afternoon"
        else:
            prefix = "Good evening"
        first_name = self.get_first_name(person_name)
        return f"{prefix}, {first_name}" if first_name else prefix

    def complete_setup(self, person_name: str):
        validated_name = self.validate_name(person_name)
        profile = self.get_profile()
        if profile is None:
            profile = self.profile_repository.create_profile(validated_name)
        else:
            profile = self.profile_repository.update_name(profile, validated_name)
        self.profile_repository.set_setup_completed(profile, True)
        return profile

    def update_profile_name(self, person_name: str):
        validated_name = self.validate_name(person_name)
        profile = self.get_profile()
        if profile is None:
            profile = self.profile_repository.create_profile(validated_name)
            self.profile_repository.set_setup_completed(profile, True)
        else:
            profile = self.profile_repository.update_name(profile, validated_name)
        return profile

    def reset_setup(self):
        profile = self.get_profile()
        if profile:
            self.profile_repository.reset_setup(profile)
        return profile
