from ..extensions import db
from ..models.user_profile import UserProfile


class ProfileRepository:
    def get_profile(self):
        return UserProfile.query.first()

    def create_profile(self, person_name: str) -> UserProfile:
        profile = UserProfile(person_name=person_name.strip(), setup_completed=False)
        db.session.add(profile)
        db.session.commit()
        return profile

    def update_name(self, profile: UserProfile, person_name: str) -> UserProfile:
        profile.person_name = person_name.strip()
        db.session.commit()
        return profile

    def set_setup_completed(
        self, profile: UserProfile, completed: bool = True
    ) -> UserProfile:
        profile.setup_completed = completed
        db.session.commit()
        return profile

    def reset_setup(self, profile: UserProfile) -> UserProfile:
        profile.setup_completed = False
        db.session.commit()
        return profile
